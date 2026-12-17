package com.paylink.paylink.accountwallet.service;

import java.nio.charset.StandardCharsets;
import java.util.Locale;

import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.paylink.paylink.accountwallet.domain.Customer;
import com.paylink.paylink.accountwallet.repository.AccountRepository;
import com.paylink.paylink.shared.contracts.AccountAccessPort;
import com.paylink.paylink.shared.contracts.VerificationLevel;

@Service
public class AccountService implements AccountAccessPort {

    private final AccountRepository accountRepository;

    private final BCryptPasswordEncoder passwordEncoder =
            new BCryptPasswordEncoder();

    public AccountService(AccountRepository accountRepository) {
        this.accountRepository = accountRepository;
    }

    @Transactional
    public Customer registerCustomer(
            String fullName,
            String email,
            String password
    ) {

        if (fullName == null || fullName.isBlank()
                || fullName.strip().length() > 150) {
            throw new IllegalArgumentException("Invalid full name");
        }

        email = normalizeEmail(email);

        if (email.length() > 255
                || !email.matches("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")) {
            throw new IllegalArgumentException("Invalid email");
        }

        if (password == null || password.length() < 8
                || password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new IllegalArgumentException("Invalid password length");
        }

        if (accountRepository.findByEmail(email).isPresent()) {
            throw new IllegalArgumentException("Email already registered");
        }

        String passwordHash = passwordEncoder.encode(password);

        Long customerId = accountRepository.createCustomer(
                fullName.strip(),
                email,
                passwordHash
        );

        accountRepository.createWallet(customerId);

        return getAccount(customerId);
    }

    @Transactional(readOnly = true)
    public Customer authenticateCustomer(
            String email,
            String password
    ) {

        email = normalizeEmail(email);

        if (password == null
                || password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new IllegalArgumentException("Invalid credentials");
        }

        String passwordHash = accountRepository
                .findPasswordHash(email)
                .orElseThrow(() ->
                        new IllegalArgumentException("Invalid credentials")
                );

        if (!passwordEncoder.matches(password, passwordHash)) {
            throw new IllegalArgumentException("Invalid credentials");
        }

        return accountRepository.findByEmail(email)
                .orElseThrow(() ->
                        new IllegalArgumentException("Invalid credentials")
                );
    }

    public Customer getAccount(Long customerId) {

        return accountRepository.findById(customerId)
                .orElseThrow(() ->
                        new IllegalArgumentException("Customer not found")
                );
    }

    @Transactional
    public Customer upgradeVerification(Long customerId) {

        getAccount(customerId);

        accountRepository.upgradeVerification(customerId);

        return getAccount(customerId);
    }

    @Override
    public VerificationLevel getVerificationLevel(Long customerId) {

        return accountRepository.findVerificationLevel(customerId)
                .orElseThrow(() ->
                        new IllegalArgumentException("Customer not found")
                );
    }

    @Override
    public boolean getAccountRestrictionStatus(Long customerId) {

        getVerificationLevel(customerId);

        return accountRepository.hasActiveRestriction(customerId);
    }

    @Transactional
    public void applyBlock(Long customerId, String reason) {

        getAccount(customerId);

        if (reason == null || reason.isBlank()
                || reason.length() > 255) {
            throw new IllegalArgumentException("Invalid block reason");
        }

        accountRepository.applyManualBlock(customerId, reason);
    }

    @Transactional
    public void liftManualBlock(Long customerId) {

        getAccount(customerId);

        accountRepository.liftManualBlock(customerId);
    }

    private String normalizeEmail(String email) {

        if (email == null || email.isBlank()) {
            throw new IllegalArgumentException("Email is required");
        }

        return email.strip().toLowerCase(Locale.ROOT);
    }
}
