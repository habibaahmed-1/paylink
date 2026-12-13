package com.paylink.paylink.accountwallet;

import org.junit.jupiter.api.AfterEach;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabase;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabaseBuilder;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabaseType;

import com.paylink.paylink.accountwallet.domain.Customer;
import com.paylink.paylink.accountwallet.repository.JdbcAccountRepository;
import com.paylink.paylink.accountwallet.service.AccountService;
import com.paylink.paylink.shared.contracts.VerificationLevel;

class AccountLifecycleTest {

    private EmbeddedDatabase database;
    private JdbcTemplate jdbc;
    private AccountService service;

    @BeforeEach
    void setUp() {

        database = new EmbeddedDatabaseBuilder()
                .generateUniqueName(true)
                .setType(EmbeddedDatabaseType.H2)
                .addScript(
                    "db/migration/V205__create_wallet_ledger.sql"
                )
                .addScript(
                    "db/migration/V2026121305__create_customer_accounts.sql"
                )
                .addScript(
                    "db/migration/V2026121402__link_wallets_to_customers.sql"
                )
                .build();

        jdbc = new JdbcTemplate(database);

        service = new AccountService(
                new JdbcAccountRepository(jdbc)
        );
    }

    @AfterEach
    void tearDown() {
        database.shutdown();
    }

    private Customer register() {

        return service.registerCustomer(
                "Test Customer",
                "customer@example.com",
                "Password123"
        );
    }

    @Test
    void shouldRegisterCustomerAndCreateWallet() {

        Customer customer = register();

        assertNotNull(customer.id());
        assertNotNull(customer.walletId());

        assertEquals(
                VerificationLevel.BASIC,
                customer.verificationLevel()
        );

        assertEquals(
                "customer@example.com",
                customer.email()
        );

        Long ownerId = jdbc.queryForObject("""
                SELECT customer_id
                FROM wallets
                WHERE id = ?
                """,
                Long.class,
                customer.walletId()
        );

        assertEquals(customer.id(), ownerId);
    }

    @Test
    void shouldStoreHashedPassword() {

        Customer customer = register();

        String hash = jdbc.queryForObject("""
                SELECT password_hash
                FROM customers
                WHERE id = ?
                """,
                String.class,
                customer.id()
        );

        assertNotNull(hash);
        assertNotEquals("Password123", hash);
        assertTrue(hash.startsWith("$2"));
    }

    @Test
    void shouldAuthenticateValidCredentials() {

        Customer customer = register();

        Customer authenticated =
                service.authenticateCustomer(
                        "customer@example.com",
                        "Password123"
                );

        assertEquals(customer.id(), authenticated.id());
    }

    @Test
    void shouldRejectWrongPassword() {

        register();

        assertThrows(
                IllegalArgumentException.class,
                () -> service.authenticateCustomer(
                        "customer@example.com",
                        "WrongPassword"
                )
        );
    }

    @Test
    void shouldRejectDuplicateEmail() {

        register();

        assertThrows(
                IllegalArgumentException.class,
                () -> service.registerCustomer(
                        "Another Customer",
                        "CUSTOMER@example.com",
                        "Password456"
                )
        );
    }

    @Test
    void shouldRejectInvalidRegistration() {

        assertThrows(
                IllegalArgumentException.class,
                () -> service.registerCustomer(
                        "",
                        "invalid-email",
                        "123"
                )
        );
    }

    @Test
    void shouldUpgradeVerification() {

        Customer customer = register();

        Customer upgraded =
                service.upgradeVerification(customer.id());

        assertEquals(
                VerificationLevel.VERIFIED,
                upgraded.verificationLevel()
        );
    }

    @Test
    void shouldBlockAndUnblockCustomer() {

        Customer customer = register();

        assertFalse(
                service.getAccountRestrictionStatus(
                        customer.id()
                )
        );

        service.applyBlock(
                customer.id(),
                "Manual review"
        );

        assertTrue(
                service.getAccountRestrictionStatus(
                        customer.id()
                )
        );

        service.liftManualBlock(customer.id());

        assertFalse(
                service.getAccountRestrictionStatus(
                        customer.id()
                )
        );
    }

    @Test
    void shouldPreserveVelocityBlockAfterManualUnblock() {

        Customer customer = register();

        jdbc.update("""
                INSERT INTO account_restrictions (
                    customer_id,
                    restriction_type,
                    reason,
                    active
                )
                VALUES (?, 'VELOCITY', 'Velocity limit', TRUE)
                """, customer.id());

        service.applyBlock(
                customer.id(),
                "Manual review"
        );

        service.liftManualBlock(customer.id());

        assertTrue(
                service.getAccountRestrictionStatus(
                        customer.id()
                )
        );
    }

    @Test
    void shouldNotCreateDuplicateManualBlocks() {

        Customer customer = register();

        service.applyBlock(customer.id(), "First block");
        service.applyBlock(customer.id(), "Second block");

        Integer count = jdbc.queryForObject("""
                SELECT COUNT(*)
                FROM account_restrictions
                WHERE customer_id = ?
                AND restriction_type = 'MANUAL'
                AND active = TRUE
                """,
                Integer.class,
                customer.id()
        );

        assertEquals(1, count);
    }
}