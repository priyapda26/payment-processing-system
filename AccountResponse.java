package com.priya.payments.dto;

import com.priya.payments.entity.Account;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record AccountResponse(
        UUID id,
        String holderName,
        String email,
        BigDecimal balance,
        String currency,
        Instant createdAt
) {
    public static AccountResponse from(Account a) {
        return new AccountResponse(a.getId(), a.getHolderName(), a.getEmail(),
                a.getBalance(), a.getCurrency(), a.getCreatedAt());
    }
}
