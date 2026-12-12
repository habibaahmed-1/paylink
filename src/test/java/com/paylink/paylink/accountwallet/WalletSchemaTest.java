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

class WalletSchemaTest {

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
                            "db/migration/V205__create_wallet_ledger.sql"
                        )
                );

        populator.execute(dataSource);

        jdbc = new JdbcTemplate(dataSource);

        jdbc.update("INSERT INTO wallets (id) VALUES (1)");
    }

    @Test
    void shouldStoreLedgerEntry() {

        jdbc.update("""
                INSERT INTO wallet_ledger_entries
                (wallet_id, available_delta, held_delta,
                 operation_type, reference)
                VALUES (1, 200.00, 0.00, 'CREDIT', 'REF-001')
                """);

        Integer count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM wallet_ledger_entries",
                Integer.class
        );

        assertEquals(1, count);
    }

    @Test
    void shouldRejectDuplicateReference() {

        String sql = """
                INSERT INTO wallet_ledger_entries
                (wallet_id, available_delta, held_delta,
                 operation_type, reference)
                VALUES (1, 200.00, 0.00, 'CREDIT', 'REF-001')
                """;

        jdbc.update(sql);

        assertThrows(
                DataIntegrityViolationException.class,
                () -> jdbc.update(sql)
        );
    }

    @Test
    void shouldRejectUnknownWallet() {

        assertThrows(
                DataIntegrityViolationException.class,
                () -> jdbc.update("""
                    INSERT INTO wallet_ledger_entries
                    (wallet_id, available_delta, held_delta,
                     operation_type, reference)
                    VALUES (999, 200.00, 0.00, 'CREDIT', 'REF-001')
                    """)
        );
    }
}
