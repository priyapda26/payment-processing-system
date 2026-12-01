package com.priya.payments.service;

import com.priya.payments.dto.CreateAccountRequest;
import com.priya.payments.entity.Account;
import com.priya.payments.exception.InvalidPaymentException;
import com.priya.payments.exception.ResourceNotFoundException;
import com.priya.payments.repository.AccountRepository;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AccountService {

    private final AccountRepository accounts;

    public AccountService(AccountRepository accounts) {
        this.accounts = accounts;
    }

    @Transactional
    public Account create(CreateAccountRequest req) {
        if (accounts.existsByEmail(req.email())) {
            throw new InvalidPaymentException("An account with this email already exists");
        }
        BigDecimal opening = req.openingBalance() == null ? BigDecimal.ZERO : req.openingBalance();
        return accounts.save(new Account(req.holderName(), req.email(), req.currency(), opening));
    }

    @Transactional(readOnly = true)
    public List<Account> list() {
        return accounts.findAll(Sort.by(Sort.Direction.ASC, "createdAt"));
    }

    @Transactional(readOnly = true)
    public Account get(UUID id) {
        return accounts.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Account not found: " + id));
    }

    @Transactional
    public Account deposit(UUID id, BigDecimal amount) {
        Account account = accounts.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("Account not found: " + id));
        account.credit(amount);
        return account;
    }
}
