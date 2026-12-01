package com.priya.payments.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

public record CreateAccountRequest(
        @NotBlank @Size(max = 100) String holderName,
        @NotBlank @Email @Size(max = 150) String email,
        @NotBlank @Pattern(regexp = "[A-Z]{3}", message = "must be a 3-letter ISO currency code, e.g. USD") String currency,
        @DecimalMin(value = "0.00") @Digits(integer = 17, fraction = 2) BigDecimal openingBalance
) {
}
