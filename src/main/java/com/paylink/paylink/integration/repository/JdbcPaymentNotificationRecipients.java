package com.paylink.paylink.integration.repository;

import com.paylink.paylink.integration.ports.PaymentNotificationRecipientLookup;
import com.paylink.paylink.integration.service.PaymentNotificationService.Recipient;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.Objects;
import java.util.Optional;

@Repository
public class JdbcPaymentNotificationRecipients implements PaymentNotificationRecipientLookup {

    private final JdbcTemplate jdbc;

    public JdbcPaymentNotificationRecipients(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public void record(String paymentReference, Recipient recipient) {
        Objects.requireNonNull(recipient, "recipient is required");

        Recipient snapshot = new Recipient(
                clean(recipient.mobileNumber()),
                recipient.guest() ? null : clean(recipient.pushToken()),
                recipient.guest()
        );

        int inserted = jdbc.update("""
                INSERT INTO payment_notification_recipients
                    (payment_reference, mobile_number, push_token, guest)
                VALUES (?, ?, ?, ?)
                ON CONFLICT DO NOTHING
                """,
                paymentReference,
                snapshot.mobileNumber(),
                snapshot.pushToken(),
                snapshot.guest());

        if (inserted == 0 && !findByPaymentReference(paymentReference).filter(snapshot::equals).isPresent()) {
            throw new IllegalStateException("Payment already has a different notification recipient");
        }
    }

    @Override
    public Optional<Recipient> findByPaymentReference(String paymentReference) {
        return jdbc.query("""
                SELECT mobile_number, push_token, guest
                FROM payment_notification_recipients
                WHERE payment_reference = ?
                """,
                (rs, rowNumber) -> new Recipient(
                        rs.getString("mobile_number"),
                        rs.getString("push_token"),
                        rs.getBoolean("guest")
                ),
                paymentReference
        ).stream().findFirst();
    }

    private static String clean(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}