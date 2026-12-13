package com.paylink.paylink.accountwallet.repository;

import java.util.Optional;

import com.paylink.paylink.accountwallet.domain.Customer;
import com.paylink.paylink.shared.contracts.VerificationLevel;

public interface AccountRepository {

    Optional<VerificationLevel> findVerificationLevel(Long customerId);

    boolean hasActiveRestriction(Long customerId);

    Long createCustomer(
            String fullName,
            String email,
            String passwordHash
    );

    void createWallet(Long customerId);

    Optional<Customer> findById(Long customerId);

    Optional<Customer> findByEmail(String email);

    Optional<String> findPasswordHash(String email);

    void upgradeVerification(Long customerId);

    void applyManualBlock(Long customerId, String reason);

    void liftManualBlock(Long customerId);
}