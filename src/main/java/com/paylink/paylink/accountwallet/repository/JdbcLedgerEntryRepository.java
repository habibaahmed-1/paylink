package com.paylink.paylink.accountwallet.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import com.paylink.paylink.accountwallet.domain.LedgerEntry;

@Repository
public class JdbcLedgerEntryRepository
        implements LedgerEntryRepository {

    private final JdbcTemplate jdbc;

    public JdbcLedgerEntryRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    private final RowMapper<LedgerEntry> rowMapper =
            (rs, rowNum) -> new LedgerEntry(
                    rs.getLong("wallet_id"),
                    rs.getBigDecimal("available_delta"),
                    rs.getBigDecimal("held_delta"),
                    rs.getString("operation_type"),
                    rs.getString("reference")
            );

    @Override
    public List<LedgerEntry> findByWalletId(Long walletId) {

        return jdbc.query("""
                SELECT wallet_id, available_delta,
                       held_delta, operation_type, reference
                FROM wallet_ledger_entries
                WHERE wallet_id = ?
                ORDER BY id
                """, rowMapper, walletId);
    }

    @Override
    public void append(LedgerEntry entry) {

        jdbc.update("""
                INSERT INTO wallet_ledger_entries
                (wallet_id, available_delta, held_delta,
                 operation_type, reference)
                VALUES (?, ?, ?, ?, ?)
                """,
                entry.walletId(),
                entry.availableDelta(),
                entry.heldDelta(),
                entry.operationType(),
                entry.reference()
        );
    }

    @Override
    public Optional<LedgerEntry> findByReferenceAndOperationType(
            String reference,
            String operationType
    ) {

        List<LedgerEntry> entries = jdbc.query("""
                SELECT wallet_id, available_delta,
                       held_delta, operation_type, reference
                FROM wallet_ledger_entries
                WHERE reference = ?
                AND operation_type = ?
                """, rowMapper, reference, operationType);

        return entries.stream().findFirst();
    }

        @Override
        public boolean lockWallet(Long walletId) {

                List<Long> walletIds = jdbc.query("""
                        SELECT id
                        FROM wallets
                        WHERE id = ?
                        FOR UPDATE
                        """,
                        (rs, rowNum) -> rs.getLong("id"),
                        walletId
                );

                return !walletIds.isEmpty();
        }
}