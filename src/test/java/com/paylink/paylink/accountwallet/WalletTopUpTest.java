package com.paylink.paylink.accountwallet;

import java.math.BigDecimal;

import org.junit.jupiter.api.AfterEach;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabase;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabaseBuilder;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabaseType;

import com.paylink.paylink.accountwallet.repository.JdbcLedgerEntryRepository;
import com.paylink.paylink.accountwallet.service.WalletService;

class WalletTopUpTest {

    private EmbeddedDatabase database;
    private WalletService service;

    @BeforeEach
    void setUp() {

        database = new EmbeddedDatabaseBuilder()
                .generateUniqueName(true)
                .setType(EmbeddedDatabaseType.H2)
                .addScript(
                    "db/migration/V205__create_wallet_ledger.sql"
                )
                .build();

        JdbcTemplate jdbc = new JdbcTemplate(database);

        jdbc.update("INSERT INTO wallets (id) VALUES (1)");

        service = new WalletService(
                new JdbcLedgerEntryRepository(jdbc)
        );
    }

    @AfterEach
    void tearDown() {
        database.shutdown();
    }

    @Test
    void shouldTopUpWallet() {

        assertTrue(service.topUp(
                1L, new BigDecimal("500.00"), "REQ-1"
        ));

        assertEquals(
                new BigDecimal("500.00"),
                service.getBalance(1L).availableBalance()
        );
    }

    @Test
    void shouldNotCreditDuplicateTopUp() {

        assertTrue(service.topUp(
                1L, new BigDecimal("500.00"), "REQ-1"
        ));

        assertTrue(service.topUp(
                1L, new BigDecimal("500.00"), "REQ-1"
        ));

        assertEquals(
                new BigDecimal("500.00"),
                service.getBalance(1L).availableBalance()
        );

        assertEquals(1, service.getHistory(1L).size());
    }

    @Test
    void shouldRejectConflictingTopUp() {

        assertTrue(service.topUp(
                1L, new BigDecimal("500.00"), "REQ-1"
        ));

        assertFalse(service.topUp(
                1L, new BigDecimal("700.00"), "REQ-1"
        ));

        assertEquals(
                new BigDecimal("500.00"),
                service.getBalance(1L).availableBalance()
        );
    }

    @Test
    void shouldRejectNegativeAmount() {

        assertFalse(service.topUp(
                1L, new BigDecimal("-100.00"), "REQ-1"
        ));
    }

    @Test
    void shouldRejectBelowMinimum() {

        assertFalse(service.topUp(
                1L, new BigDecimal("4.99"), "REQ-1"
        ));
    }

    @Test
    void shouldRejectAboveMaximum() {

        assertFalse(service.topUp(
                1L, new BigDecimal("10000.01"), "REQ-1"
        ));
    }

    @Test
    void shouldRejectUnknownWallet() {

        assertFalse(service.topUp(
                999L, new BigDecimal("500.00"), "REQ-1"
        ));
    }

    @Test
    void shouldReturnWalletHistory() {

        assertTrue(service.topUp(
                1L, new BigDecimal("100.00"), "REQ-1"
        ));

        assertTrue(service.topUp(
                1L, new BigDecimal("200.00"), "REQ-2"
        ));

        var history = service.getHistory(1L);

        assertEquals(2, history.size());

        assertEquals("CREDIT", history.get(0).operationType());

        assertEquals("TOPUP:REQ-1", history.get(0).reference());

        assertEquals("TOPUP:REQ-2", history.get(1).reference());
    }
}
