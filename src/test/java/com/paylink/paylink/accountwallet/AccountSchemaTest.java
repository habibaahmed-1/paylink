package com.paylink.paylink.accountwallet;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;

class AccountSchemaTest {

    private JdbcTemplate jdbc;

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
                            "db/migration/V2026121301__create_customer_accounts.sql"
                        )
                );

        populator.execute(dataSource);

        jdbc = new JdbcTemplate(dataSource);

        jdbc.update("""
            INSERT INTO customers
            (id, full_name, email, password_hash)
            VALUES (1, 'Test Customer',
                    'test@example.com', 'test-hash')
            """);
    }

    @Test
    void shouldDefaultCustomerToBasicVerification() {
        String level = jdbc.queryForObject(
                "SELECT verification_level FROM customers WHERE id = 1",
                String.class
        );

        assertEquals("BASIC", level);
    }

    @Test
    void shouldRejectInvalidVerificationLevel() {
        assertThrows(
                DataIntegrityViolationException.class,
                () -> jdbc.update("""
                    UPDATE customers
                    SET verification_level = 'INVALID'
                    WHERE id = 1
                    """)
        );
    }

    @Test
    void shouldStoreAccountRestriction() {
        jdbc.update("""
            INSERT INTO account_restrictions
            (customer_id, restriction_type)
            VALUES (1, 'MANUAL')
            """);

        Boolean active = jdbc.queryForObject(
                """
                SELECT active FROM account_restrictions
                WHERE customer_id = 1
                """,
                Boolean.class
        );

        assertEquals(Boolean.TRUE, active);
    }

    @Test
    void shouldRejectRestrictionForUnknownCustomer() {
        assertThrows(
                DataIntegrityViolationException.class,
                () -> jdbc.update("""
                    INSERT INTO account_restrictions
                    (customer_id, restriction_type)
                    VALUES (999, 'MANUAL')
                    """)
        );
    }
}