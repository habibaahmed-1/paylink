package com.paylink.paylink.accountwallet.repository;

import java.util.Optional;

import com.paylink.paylink.shared.contracts.VerificationLevel;

public interface AccountRepository {

    Optional<VerificationLevel> findVerificationLevel(Long customerId);

    boolean hasActiveRestriction(Long customerId);
}