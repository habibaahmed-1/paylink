package com.paylink.paylink.accountwallet;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.transaction.interceptor.TransactionInterceptor;

import com.paylink.paylink.accountwallet.domain.LedgerEntry;
import com.paylink.paylink.accountwallet.repository.JdbcLedgerEntryRepository;
import com.paylink.paylink.accountwallet.service.WalletService;
import com.paylink.paylink.shared.contracts.WalletPort;

class WalletConcurrencyTest {

    private JdbcTemplate jdbc;
    private WalletPort service;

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

        CyclicBarrier readBarrier = new CyclicBarrier(2);

        JdbcLedgerEntryRepository repository =
                new JdbcLedgerEntryRepository(jdbc) {

            @Override
            public List<LedgerEntry> findByWalletId(Long walletId) {

                List<LedgerEntry> entries =
                        super.findByWalletId(walletId);

                // Force concurrent reads when there is no transaction.
                if (!org.springframework.transaction.support
                        .TransactionSynchronizationManager
                        .isActualTransactionActive()) {

                    try {
                        readBarrier.await(5, TimeUnit.SECONDS);
                    } catch (Exception e) {
                        throw new IllegalStateException(e);
                    }
                }

                return entries;
            }
        };

        WalletService target = new WalletService(repository);

        TransactionInterceptor interceptor =
                new TransactionInterceptor(
                        new DataSourceTransactionManager(dataSource),
                        new AnnotationTransactionAttributeSource()
                );

        ProxyFactory factory = new ProxyFactory(target);

        factory.addAdvice(interceptor);

        service = (WalletPort) factory.getProxy();

        assertTrue(service.creditWallet(
                1L,
                new BigDecimal("500.00"),
                "TOPUP-001"
        ));
    }

    @Test
    void shouldAllowOnlyOneConcurrentPayment() throws Exception {

        ExecutorService executor =
                Executors.newFixedThreadPool(2);

        CountDownLatch start = new CountDownLatch(1);

        try {

            Future<Boolean> first = executor.submit(() -> {
                start.await();

                return service.holdFunds(
                        1L,
                        new BigDecimal("400.00"),
                        "PAY-001"
                );
            });

            Future<Boolean> second = executor.submit(() -> {
                start.await();

                return service.holdFunds(
                        1L,
                        new BigDecimal("400.00"),
                        "PAY-002"
                );
            });

            start.countDown();

            boolean firstResult =
                    first.get(10, TimeUnit.SECONDS);

            boolean secondResult =
                    second.get(10, TimeUnit.SECONDS);

            assertNotEquals(firstResult, secondResult);

            BigDecimal available = jdbc.queryForObject("""
                    SELECT SUM(available_delta)
                    FROM wallet_ledger_entries
                    WHERE wallet_id = 1
                    """, BigDecimal.class);

            BigDecimal held = jdbc.queryForObject("""
                    SELECT SUM(held_delta)
                    FROM wallet_ledger_entries
                    WHERE wallet_id = 1
                    """, BigDecimal.class);

            assertEquals(new BigDecimal("100.00"), available);
            assertEquals(new BigDecimal("400.00"), held);

        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void shouldAllowOnlyOneTerminalOperation() throws Exception {

        assertTrue(service.holdFunds(
                1L,
                new BigDecimal("300.00"),
                "PAY-003"
        ));

        ExecutorService executor =
                Executors.newFixedThreadPool(2);

        CountDownLatch start = new CountDownLatch(1);

        try {
            Future<Boolean> capture = executor.submit(() -> {
                start.await();
                return service.captureHeldFunds("PAY-003");
            });

            Future<Boolean> release = executor.submit(() -> {
                start.await();
                return service.releaseHeldFunds("PAY-003");
            });

            start.countDown();

            boolean captured = capture.get(10, TimeUnit.SECONDS);
            boolean released = release.get(10, TimeUnit.SECONDS);

            assertNotEquals(captured, released);

            Integer terminalEntries = jdbc.queryForObject("""
                    SELECT COUNT(*)
                    FROM wallet_ledger_entries
                    WHERE reference = 'PAY-003'
                    AND operation_type IN ('CAPTURE', 'RELEASE')
                    """, Integer.class);

            assertEquals(1, terminalEntries);

            BigDecimal held = jdbc.queryForObject("""
                    SELECT SUM(held_delta)
                    FROM wallet_ledger_entries
                    WHERE wallet_id = 1
                    """, BigDecimal.class);

            assertEquals(new BigDecimal("0.00"), held);

            BigDecimal available = jdbc.queryForObject("""
                    SELECT SUM(available_delta)
                    FROM wallet_ledger_entries
                    WHERE wallet_id = 1
                    """, BigDecimal.class);

            assertEquals(
                    captured
                        ? new BigDecimal("200.00")
                        : new BigDecimal("500.00"),
                    available
            );

        } finally {
            executor.shutdownNow();
        }
    }
}