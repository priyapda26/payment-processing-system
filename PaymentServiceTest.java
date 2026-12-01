package com.priya.payments;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.priya.payments.dto.CreatePaymentRequest;
import com.priya.payments.entity.Account;
import com.priya.payments.entity.Payment;
import com.priya.payments.entity.PaymentStatus;
import com.priya.payments.exception.InvalidPaymentException;
import com.priya.payments.repository.AccountRepository;
import com.priya.payments.repository.PaymentRepository;
import com.priya.payments.service.PaymentService;
import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class PaymentServiceTest {

    @Mock PaymentRepository payments;
    @Mock AccountRepository accounts;

    PaymentService service;
    Account alice;
    Account bob;

    @BeforeEach
    void setUp() {
        service = new PaymentService(payments, accounts);
        alice = new Account("Alice", "alice@example.com", "USD", new BigDecimal("100.00"));
        bob = new Account("Bob", "bob@example.com", "USD", new BigDecimal("20.00"));
        ReflectionTestUtils.setField(alice, "id", UUID.randomUUID());
        ReflectionTestUtils.setField(bob, "id", UUID.randomUUID());
        when(accounts.findByIdForUpdate(alice.getId())).thenReturn(Optional.of(alice));
        when(accounts.findByIdForUpdate(bob.getId())).thenReturn(Optional.of(bob));
        when(payments.findByIdempotencyKey(any())).thenReturn(Optional.empty());
        when(payments.save(any(Payment.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    private CreatePaymentRequest request(String amount) {
        return new CreatePaymentRequest(alice.getId(), bob.getId(), new BigDecimal(amount), "USD", "test");
    }

    @Test
    void completesPaymentAndMovesFunds() {
        Payment p = service.createPayment("key-1", request("30.00"));

        assertThat(p.getStatus()).isEqualTo(PaymentStatus.COMPLETED);
        assertThat(alice.getBalance()).isEqualByComparingTo("70.00");
        assertThat(bob.getBalance()).isEqualByComparingTo("50.00");
    }

    @Test
    void recordsFailedPaymentWhenFundsAreInsufficient() {
        Payment p = service.createPayment("key-2", request("500.00"));

        assertThat(p.getStatus()).isEqualTo(PaymentStatus.FAILED);
        assertThat(p.getFailureReason()).isEqualTo("Insufficient funds");
        assertThat(alice.getBalance()).isEqualByComparingTo("100.00");
        assertThat(bob.getBalance()).isEqualByComparingTo("20.00");
    }

    @Test
    void rejectsSameSourceAndDestination() {
        CreatePaymentRequest same = new CreatePaymentRequest(alice.getId(), alice.getId(),
                new BigDecimal("5.00"), "USD", null);

        assertThatThrownBy(() -> service.createPayment("key-3", same))
                .isInstanceOf(InvalidPaymentException.class);
    }

    @Test
    void rejectsCurrencyMismatch() {
        CreatePaymentRequest eur = new CreatePaymentRequest(alice.getId(), bob.getId(),
                new BigDecimal("5.00"), "EUR", null);

        assertThatThrownBy(() -> service.createPayment("key-4", eur))
                .isInstanceOf(InvalidPaymentException.class);
    }

    @Test
    void replayedIdempotencyKeyReturnsOriginalPaymentWithoutMovingMoneyAgain() {
        Payment original = new Payment("key-5", alice.getId(), bob.getId(),
                new BigDecimal("30.00"), "USD", "test");
        original.markCompleted();
        when(payments.findByIdempotencyKey("key-5")).thenReturn(Optional.of(original));

        Payment replay = service.createPayment("key-5", request("30.00"));

        assertThat(replay).isSameAs(original);
        assertThat(alice.getBalance()).isEqualByComparingTo("100.00");
    }
}
