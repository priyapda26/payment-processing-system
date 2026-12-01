package com.priya.payments;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class PaymentFlowIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;

    private String createAccount(String name, String email, String balance) throws Exception {
        String body = """
                {"holderName":"%s","email":"%s","currency":"USD","openingBalance":%s}
                """.formatted(name, email, balance);
        String json = mvc.perform(post("/api/accounts").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return mapper.readTree(json).get("id").asText();
    }

    private String paymentBody(String from, String to, String amount) {
        return """
                {"sourceAccountId":"%s","destinationAccountId":"%s","amount":%s,"currency":"USD","description":"it"}
                """.formatted(from, to, amount);
    }

    @Test
    void paymentIsIdempotentAndRefundRestoresBalances() throws Exception {
        String a = createAccount("Asha", "asha@example.com", "100.00");
        String b = createAccount("Ben", "ben@example.com", "0.00");

        String first = mvc.perform(post("/api/payments")
                        .header("Idempotency-Key", "it-key-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(paymentBody(a, b, "40.00")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andReturn().getResponse().getContentAsString();
        String paymentId = mapper.readTree(first).get("id").asText();

        // Replay with the same key: same payment, money is not moved twice.
        mvc.perform(post("/api/payments")
                        .header("Idempotency-Key", "it-key-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(paymentBody(a, b, "40.00")))
                .andExpect(jsonPath("$.id").value(paymentId));

        mvc.perform(get("/api/accounts/" + a)).andExpect(jsonPath("$.balance").value(60.00));
        mvc.perform(get("/api/accounts/" + b)).andExpect(jsonPath("$.balance").value(40.00));

        mvc.perform(post("/api/payments/" + paymentId + "/refund"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REFUNDED"));

        JsonNode accountA = mapper.readTree(
                mvc.perform(get("/api/accounts/" + a)).andReturn().getResponse().getContentAsString());
        assertThat(accountA.get("balance").decimalValue()).isEqualByComparingTo("100.00");
    }

    @Test
    void insufficientFundsReturns422AndMissingHeaderReturns400() throws Exception {
        String a = createAccount("Cara", "cara@example.com", "10.00");
        String b = createAccount("Dev", "dev@example.com", "0.00");

        mvc.perform(post("/api/payments")
                        .header("Idempotency-Key", "it-key-2")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(paymentBody(a, b, "999.00")))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.status").value("FAILED"));

        mvc.perform(post("/api/payments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(paymentBody(a, b, "1.00")))
                .andExpect(status().isBadRequest());
    }
}
