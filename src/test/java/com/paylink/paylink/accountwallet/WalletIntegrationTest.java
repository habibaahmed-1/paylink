package com.paylink.paylink.accountwallet;

import java.math.BigDecimal;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;

import com.paylink.paylink.accountwallet.domain.WalletBalance;
import com.paylink.paylink.accountwallet.repository.JdbcLedgerEntryRepository;
import com.paylink.paylink.accountwallet.service.WalletService;

class WalletIntegrationTest {

    private WalletService service;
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

        JdbcLedgerEntryRepository repository =
                new JdbcLedgerEntryRepository(jdbc);

        service = new WalletService(repository);
    }

    @Test
    void shouldCreditWalletAndReadBalance() {

        boolean result = service.creditWallet(
                1L,
                new BigDecimal("200.00"),
                "REF-001"
        );

        assertTrue(result);

        WalletBalance balance = service.getBalance(1L);

        assertEquals(
                new BigDecimal("200.00"),
                balance.availableBalance()
        );

        assertEquals(
                new BigDecimal("0.00"),
                balance.heldBalance()
        );
    }
     @Test
        void shouldNotStoreDuplicateCredit() {

                BigDecimal amount = new BigDecimal("200.00");

                assertTrue(service.creditWallet(
                        1L, amount, "REF-001"
                ));

                assertTrue(service.creditWallet(
                        1L, amount, "REF-001"
                ));

                WalletBalance balance = service.getBalance(1L);

                assertEquals(amount, balance.availableBalance());

                Integer count = jdbc.queryForObject(
                        "SELECT COUNT(*) FROM wallet_ledger_entries",
                        Integer.class
                );

                assertEquals(1, count);
        }

}