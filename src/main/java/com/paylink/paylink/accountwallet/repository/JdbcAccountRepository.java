package com.paylink.paylink.accountwallet.repository;

import java.util.Optional;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

import com.paylink.paylink.accountwallet.domain.Customer;
import com.paylink.paylink.shared.contracts.VerificationLevel;

@Repository
public class JdbcAccountRepository implements AccountRepository {

    private final JdbcTemplate jdbc;

    public JdbcAccountRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    private final RowMapper<Customer> customerMapper =
            (rs, rowNum) -> new Customer(
                    rs.getLong("id"),
                    rs.getString("full_name"),
                    rs.getString("email"),
                    VerificationLevel.valueOf(
                            rs.getString("verification_level")
                    ),
                    rs.getObject("wallet_id", Long.class)
            );

    @Override
    public Optional<VerificationLevel> findVerificationLevel(
            Long customerId
    ) {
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

    @Override
    public Long createCustomer(
            String fullName,
            String email,
            String passwordHash
    ) {

        KeyHolder keyHolder = new GeneratedKeyHolder();

        jdbc.update(connection -> {

            var statement = connection.prepareStatement("""
                    INSERT INTO customers (
                        full_name,
                        email,
                        password_hash,
                        verification_level
                    )
                    VALUES (?, ?, ?, 'BASIC')
                    """,
                    new String[]{"id"}
            );

            statement.setString(1, fullName);
            statement.setString(2, email);
            statement.setString(3, passwordHash);

            return statement;

        }, keyHolder);

        return keyHolder.getKey().longValue();
    }

    @Override
    public void createWallet(Long customerId) {

        jdbc.update("""
                INSERT INTO wallets (customer_id)
                VALUES (?)
                """, customerId);
    }

    @Override
    public Optional<Customer> findById(Long customerId) {

        return jdbc.query("""
                SELECT c.id,
                       c.full_name,
                       c.email,
                       c.verification_level,
                       w.id AS wallet_id
                FROM customers c
                LEFT JOIN wallets w
                    ON w.customer_id = c.id
                WHERE c.id = ?
                """, customerMapper, customerId)
                .stream()
                .findFirst();
    }

    @Override
    public Optional<Customer> findByEmail(String email) {

        return jdbc.query("""
                SELECT c.id,
                       c.full_name,
                       c.email,
                       c.verification_level,
                       w.id AS wallet_id
                FROM customers c
                LEFT JOIN wallets w
                    ON w.customer_id = c.id
                WHERE c.email = ?
                """, customerMapper, email)
                .stream()
                .findFirst();
    }

    @Override
    public Optional<String> findPasswordHash(String email) {

        return jdbc.query("""
                SELECT password_hash
                FROM customers
                WHERE email = ?
                """,
                (rs, rowNum) -> rs.getString("password_hash"),
                email
        ).stream().findFirst();
    }

    @Override
    public void upgradeVerification(Long customerId) {

        jdbc.update("""
                UPDATE customers
                SET verification_level = 'VERIFIED'
                WHERE id = ?
                """, customerId);
    }

    @Override
    public void applyManualBlock(
            Long customerId,
            String reason
    ) {

        jdbc.queryForObject("""
                SELECT id
                FROM customers
                WHERE id = ?
                FOR UPDATE
                """, Long.class, customerId);

        jdbc.update("""
                INSERT INTO account_restrictions (
                    customer_id,
                    restriction_type,
                    reason,
                    active
                )
                SELECT ?, 'MANUAL', ?, TRUE
                WHERE NOT EXISTS (
                    SELECT 1
                    FROM account_restrictions
                    WHERE customer_id = ?
                    AND restriction_type = 'MANUAL'
                    AND active = TRUE
                    AND (
                        expires_at IS NULL
                        OR expires_at > CURRENT_TIMESTAMP
                    )
                )
                """,
                customerId,
                reason,
                customerId
        );
    }

    @Override
    public void liftManualBlock(Long customerId) {

        jdbc.queryForObject("""
                SELECT id
                FROM customers
                WHERE id = ?
                FOR UPDATE
                """, Long.class, customerId);

        jdbc.update("""
                UPDATE account_restrictions
                SET active = FALSE
                WHERE customer_id = ?
                AND restriction_type = 'MANUAL'
                AND active = TRUE
                """, customerId);
    }
}