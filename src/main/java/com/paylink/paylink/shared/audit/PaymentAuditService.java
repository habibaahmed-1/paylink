package com.paylink.paylink.shared.audit;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(propagation = Propagation.MANDATORY)
public class PaymentAuditService {

    private static final String INSERT_AUDIT = """
            INSERT INTO payment_audit_log (
                id, event_kind, action, actor, target_type, target_id,
                payment_reference, wallet_id, amount, currency, reason, occurred_at
            )
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """;

    private final JdbcTemplate jdbc;

    public PaymentAuditService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public void recordMoneyMovement(
            String action,
            String actor,
            long walletId,
            String paymentReference,
            BigDecimal amount,
            String reason
    ) {

        if (amount == null || amount.signum() <= 0) {
            throw new IllegalArgumentException(
                    "Audit amount must be positive"
            );
        }

        BigDecimal exactAmount =
                amount.setScale(2, RoundingMode.UNNECESSARY);

        String validAction = requiredText(action, "action");

        String validReference = requiredText(
                paymentReference, "paymentReference"
        );

        String validActor = requiredText(actor, "actor");
        String validReason = requiredText(reason, "reason");

        if (isExistingMovement(
                validAction,
                walletId,
                validReference,
                exactAmount
        )) {
            return;
        }

        jdbc.execute((ConnectionCallback<Void>) connection -> {

            var savepoint = connection.setSavepoint();

            try {

                jdbc.update(
                        INSERT_AUDIT,
                        UUID.randomUUID(),
                        "MONEY_MOVEMENT",
                        validAction,
                        validActor,
                        "WALLET",
                        Long.toString(walletId),
                        validReference,
                        walletId,
                        exactAmount,
                        "EGP",
                        validReason,
                        OffsetDateTime.now(ZoneOffset.UTC)
                );

            } catch (DuplicateKeyException exception) {

                connection.rollback(savepoint);

                if (!isExistingMovement(
                        validAction,
                        walletId,
                        validReference,
                        exactAmount
                )) {
                    throw exception;
                }

            } finally {

                connection.releaseSavepoint(savepoint);
            }

            return null;
        });
    }

    public void recordStaffAction(
            String action,
            String actor,
            String targetType,
            String targetId,
            String reason
    ) {
        jdbc.update(
                INSERT_AUDIT,
                UUID.randomUUID(),
                "STAFF_ACTION",
                requiredText(action, "action"),
                requiredText(actor, "actor"),
                requiredText(targetType, "targetType"),
                requiredText(targetId, "targetId"),
                null,
                null,
                null,
                null,
                requiredText(reason, "reason"),
                OffsetDateTime.now(ZoneOffset.UTC)
        );
    }

    private static String requiredText(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(field + " is required for audit");
        }
        return value.strip();
    }
    private boolean isExistingMovement(
        String action,
        long walletId,
        String reference,
        BigDecimal amount
    ) {

        List<BigDecimal> existingAmounts =
                jdbc.queryForList("""
                        SELECT amount
                        FROM payment_audit_log
                        WHERE event_kind = 'MONEY_MOVEMENT'
                        AND wallet_id = ?
                        AND payment_reference = ?
                        AND action = ?
                        """,
                        BigDecimal.class,
                        walletId,
                        reference,
                        action
                );

        if (existingAmounts.isEmpty()) {
            return false;
        }

        for (BigDecimal existingAmount : existingAmounts) {

            if (existingAmount.compareTo(amount) != 0) {

                throw new IllegalArgumentException(
                        "Conflicting audit movement amount"
                );
            }
        }

        return true;
    }
}