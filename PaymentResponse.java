package com.priya.payments.dto;

import com.priya.payments.entity.Payment;
import com.priya.payments.entity.PaymentStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record PaymentResponse(
        UUID id,
        String idempotencyKey,
        UUID sourceAccountId,
        UUID destinationAccountId,
        BigDecimal amount,
        String currency,
        PaymentStatus status,
        String description,
        String failureReason,
        Instant createdAt,
        Instant updatedAt
) {
    public static PaymentResponse from(Payment p) {
        return new PaymentResponse(p.getId(), p.getIdempotencyKey(), p.getSourceAccountId(),
                p.getDestinationAccountId(), p.getAmount(), p.getCurrency(), p.getStatus(),
                p.getDescription(), p.getFailureReason(), p.getCreatedAt(), p.getUpdatedAt());
    }
}
