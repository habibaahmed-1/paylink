package com.paylink.paylink.shared.audit;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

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
            throw new IllegalArgumentException("Audit amount must be positive");
        }

        BigDecimal exactAmount = amount.setScale(2, RoundingMode.UNNECESSARY);

        jdbc.update(
                INSERT_AUDIT,
                UUID.randomUUID(),
                "MONEY_MOVEMENT",
                requiredText(action, "action"),
                requiredText(actor, "actor"),
                "WALLET",
                Long.toString(walletId),
                requiredText(paymentReference, "paymentReference"),
                walletId,
                exactAmount,
                "EGP",
                requiredText(reason, "reason"),
                OffsetDateTime.now(ZoneOffset.UTC)
        );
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
}