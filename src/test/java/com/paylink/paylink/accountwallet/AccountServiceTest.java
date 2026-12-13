package com.paylink.paylink.accountwallet;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.paylink.paylink.accountwallet.repository.AccountRepository;
import com.paylink.paylink.accountwallet.service.AccountService;
import com.paylink.paylink.shared.contracts.VerificationLevel;

class AccountServiceTest {

    private AccountRepository repository;
    private AccountService service;

    @BeforeEach
    void setUp() {
        repository = mock(AccountRepository.class);
        service = new AccountService(repository);
    }

    @Test
    void shouldReturnBasicVerificationLevel() {

        when(repository.findVerificationLevel(1L))
                .thenReturn(Optional.of(VerificationLevel.BASIC));

        assertEquals(
                VerificationLevel.BASIC,
                service.getVerificationLevel(1L)
        );
    }

    @Test
    void shouldReturnVerifiedLevel() {

        when(repository.findVerificationLevel(1L))
                .thenReturn(Optional.of(VerificationLevel.VERIFIED));

        assertEquals(
                VerificationLevel.VERIFIED,
                service.getVerificationLevel(1L)
        );
    }

    @Test
    void shouldReturnTrueForRestrictedAccount() {

        when(repository.findVerificationLevel(1L))
                .thenReturn(Optional.of(VerificationLevel.BASIC));

        when(repository.hasActiveRestriction(1L))
                .thenReturn(true);

        assertTrue(service.getAccountRestrictionStatus(1L));
    }

    @Test
    void shouldReturnFalseForUnrestrictedAccount() {

        when(repository.findVerificationLevel(1L))
                .thenReturn(Optional.of(VerificationLevel.BASIC));

        when(repository.hasActiveRestriction(1L))
                .thenReturn(false);

        assertFalse(service.getAccountRestrictionStatus(1L));
    }

    @Test
    void shouldRejectUnknownCustomerVerification() {

        when(repository.findVerificationLevel(999L))
                .thenReturn(Optional.empty());

        assertThrows(
                IllegalArgumentException.class,
                () -> service.getVerificationLevel(999L)
        );
    }

    @Test
    void shouldRejectUnknownCustomerRestrictionCheck() {

        when(repository.findVerificationLevel(999L))
                .thenReturn(Optional.empty());

        assertThrows(
                IllegalArgumentException.class,
                () -> service.getAccountRestrictionStatus(999L)
        );

        verify(repository, never())
                .hasActiveRestriction(999L);
    }
}
