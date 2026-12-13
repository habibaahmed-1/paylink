package com.paylink.paylink.accountwallet.service;

import org.springframework.stereotype.Service;

import com.paylink.paylink.accountwallet.repository.AccountRepository;
import com.paylink.paylink.shared.contracts.AccountAccessPort;
import com.paylink.paylink.shared.contracts.VerificationLevel;

@Service
public class AccountService implements AccountAccessPort {

    private final AccountRepository accountRepository;

    public AccountService(AccountRepository accountRepository) {
        this.accountRepository = accountRepository;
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
}
