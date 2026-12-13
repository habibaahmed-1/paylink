package com.paylink.paylink.accountwallet;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;

import com.paylink.paylink.accountwallet.repository.JdbcAccountRepository;
import com.paylink.paylink.accountwallet.service.AccountService;
import com.paylink.paylink.shared.contracts.AccountAccessPort;
import com.paylink.paylink.shared.contracts.VerificationLevel;

class AccountIntegrationTest {

    private JdbcTemplate jdbc;
    private AccountAccessPort service;

    @BeforeEach
    void setUp() {

        DriverManagerDataSource dataSource =
                new DriverManagerDataSource(
                        "jdbc:h2:mem:" + UUID.randomUUID()
                                + ";MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
                        "sa",
                        ""
                );

        ResourceDatabasePopulator populator =
                new ResourceDatabasePopulator(
                        new ClassPathResource(
                            "db/migration/V2026121305__create_customer_accounts.sql"
                        )
                );

        populator.execute(dataSource);

        jdbc = new JdbcTemplate(dataSource);

        service = new AccountService(
                new JdbcAccountRepository(jdbc)
        );

        jdbc.update("""
            INSERT INTO customers
            (id, full_name, email, password_hash)
            VALUES (1, 'Test Customer',
                    'test@example.com', 'test-hash')
            """);
    }

    @Test
    void shouldReadVerificationLevelFromDatabase() {

        assertEquals(
                VerificationLevel.BASIC,
                service.getVerificationLevel(1L)
        );

        jdbc.update("""
            UPDATE customers
            SET verification_level = 'VERIFIED'
            WHERE id = 1
            """);

        assertEquals(
                VerificationLevel.VERIFIED,
                service.getVerificationLevel(1L)
        );
    }

    @Test
    void shouldReturnFalseWhenNoRestrictionExists() {

        assertFalse(
                service.getAccountRestrictionStatus(1L)
        );
    }

    @Test
    void shouldDetectActiveManualRestriction() {

        jdbc.update("""
            INSERT INTO account_restrictions
            (customer_id, restriction_type)
            VALUES (1, 'MANUAL')
            """);

        assertTrue(
                service.getAccountRestrictionStatus(1L)
        );
    }

    @Test
    void shouldIgnoreExpiredVelocityRestriction() {

        jdbc.update("""
            INSERT INTO account_restrictions
            (customer_id, restriction_type, expires_at)
            VALUES (
                1,
                'VELOCITY',
                TIMESTAMP '2000-01-01 00:00:00'
            )
            """);

        assertFalse(
                service.getAccountRestrictionStatus(1L)
        );
    }

    @Test
    void shouldRemainRestrictedAfterManualBlockIsLifted() {

        jdbc.update("""
            INSERT INTO account_restrictions
            (customer_id, restriction_type)
            VALUES (1, 'MANUAL')
            """);

        jdbc.update("""
            INSERT INTO account_restrictions
            (customer_id, restriction_type)
            VALUES (1, 'VELOCITY')
            """);

        jdbc.update("""
            UPDATE account_restrictions
            SET active = FALSE
            WHERE customer_id = 1
            AND restriction_type = 'MANUAL'
            """);

        assertTrue(
                service.getAccountRestrictionStatus(1L)
        );
    }

    @Test
    void shouldRejectUnknownCustomer() {

        assertThrows(
                IllegalArgumentException.class,
                () -> service.getVerificationLevel(999L)
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> service.getAccountRestrictionStatus(999L)
        );
    }
}
