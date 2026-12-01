package com.priya.payments.service;

import com.priya.payments.dto.CreatePaymentRequest;
import com.priya.payments.entity.Account;
import com.priya.payments.entity.Payment;
import com.priya.payments.entity.PaymentStatus;
import com.priya.payments.exception.InvalidPaymentException;
import com.priya.payments.exception.ResourceNotFoundException;
import com.priya.payments.repository.AccountRepository;
import com.priya.payments.repository.PaymentRepository;
import jakarta.persistence.criteria.Predicate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PaymentService {

    private final PaymentRepository payments;
    private final AccountRepository accounts;

    public PaymentService(PaymentRepository payments, AccountRepository accounts) {
        this.payments = payments;
        this.accounts = accounts;
    }

    /**
     * Creates a payment exactly once per idempotency key. Replaying the same key returns the
     * original result instead of moving money twice.
     */
    @Transactional
    public Payment createPayment(String idempotencyKey, CreatePaymentRequest req) {
        Optional<Payment> existing = payments.findByIdempotencyKey(idempotencyKey);
        if (existing.isPresent()) {
            return existing.get();
        }

        if (req.sourceAccountId().equals(req.destinationAccountId())) {
            throw new InvalidPaymentException("Source and destination accounts must be different");
        }

        Account[] pair = lockBoth(req.sourceAccountId(), req.destinationAccountId());
        Account source = pair[0];
        Account destination = pair[1];

        if (!source.getCurrency().equals(req.currency()) || !destination.getCurrency().equals(req.currency())) {
            throw new InvalidPaymentException("Payment currency must match both account currencies");
        }

        Payment payment = new Payment(idempotencyKey, source.getId(), destination.getId(),
                req.amount(), req.currency(), req.description());

        if (!source.hasSufficientFunds(req.amount())) {
            payment.markFailed("Insufficient funds");
        } else {
            source.debit(req.amount());
            destination.credit(req.amount());
            payment.markCompleted();
        }
        return payments.save(payment);
    }

    @Transactional
    public Payment refund(UUID paymentId) {
        Payment payment = payments.findById(paymentId)
                .orElseThrow(() -> new ResourceNotFoundException("Payment not found: " + paymentId));

        if (payment.getStatus() != PaymentStatus.COMPLETED) {
            throw new InvalidPaymentException("Only COMPLETED payments can be refunded (current: "
                    + payment.getStatus() + ")");
        }

        // The original destination returns the money to the original source.
        Account[] pair = lockBoth(payment.getDestinationAccountId(), payment.getSourceAccountId());
        Account destination = pair[0];
        Account source = pair[1];

        if (!destination.hasSufficientFunds(payment.getAmount())) {
            throw new InvalidPaymentException("Destination account has insufficient funds to refund this payment");
        }
        destination.debit(payment.getAmount());
        source.credit(payment.getAmount());
        payment.markRefunded();
        return payment;
    }

    @Transactional(readOnly = true)
    public Payment get(UUID id) {
        return payments.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Payment not found: " + id));
    }

    @Transactional(readOnly = true)
    public Page<Payment> search(PaymentStatus status, UUID accountId, int page, int size) {
        Specification<Payment> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            if (accountId != null) {
                predicates.add(cb.or(
                        cb.equal(root.get("sourceAccountId"), accountId),
                        cb.equal(root.get("destinationAccountId"), accountId)));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
        PageRequest pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100),
                Sort.by(Sort.Direction.DESC, "createdAt"));
        return payments.findAll(spec, pageable);
    }

    /**
     * Locks both rows in a deterministic (UUID) order so two opposite transfers between the same
     * accounts cannot deadlock. Returns the accounts in the order {first, second} as requested.
     */
    private Account[] lockBoth(UUID firstId, UUID secondId) {
        boolean firstIsLower = firstId.compareTo(secondId) < 0;
        UUID lowId = firstIsLower ? firstId : secondId;
        UUID highId = firstIsLower ? secondId : firstId;

        Account low = accounts.findByIdForUpdate(lowId)
                .orElseThrow(() -> new ResourceNotFoundException("Account not found: " + lowId));
        Account high = accounts.findByIdForUpdate(highId)
                .orElseThrow(() -> new ResourceNotFoundException("Account not found: " + highId));

        return firstIsLower ? new Account[]{low, high} : new Account[]{high, low};
    }
}
