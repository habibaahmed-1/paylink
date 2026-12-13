package com.paylink.paylink.accountwallet.repository;

import java.util.Optional;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import com.paylink.paylink.shared.contracts.VerificationLevel;

@Repository
public class JdbcAccountRepository implements AccountRepository {

    private final JdbcTemplate jdbc;

    public JdbcAccountRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<VerificationLevel> findVerificationLevel(Long customerId) {

        return jdbc.query("""
                SELECT verification_level
                FROM customers
                WHERE id = ?
                """,
                (rs, rowNum) -> VerificationLevel.valueOf(
                        rs.getString("verification_level")
                ),
                customerId
        ).stream().findFirst();
    }

    @Override
    public boolean hasActiveRestriction(Long customerId) {

        Boolean restricted = jdbc.queryForObject("""
                SELECT EXISTS (
                    SELECT 1
                    FROM account_restrictions
                    WHERE customer_id = ?
                    AND active = TRUE
                    AND (
                        expires_at IS NULL
                        OR expires_at > CURRENT_TIMESTAMP
                    )
                )
                """,
                Boolean.class,
                customerId
        );

        return Boolean.TRUE.equals(restricted);
    }
}
