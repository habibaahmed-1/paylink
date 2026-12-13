package com.paylink.paylink.integration;

import com.paylink.paylink.integration.repository.JdbcPaymentNotificationRecipients;
import com.paylink.paylink.integration.service.PaymentNotificationService.Recipient;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabase;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabaseBuilder;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabaseType;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class JdbcPaymentNotificationRecipientsTest {

    private EmbeddedDatabase database;
    private JdbcPaymentNotificationRecipients recipients;

    @BeforeEach
    void setUp() {
        database = new EmbeddedDatabaseBuilder()
                .generateUniqueName(true)
                .setType(EmbeddedDatabaseType.H2)
                .build();

        JdbcTemplate jdbc = new JdbcTemplate(database);
        jdbc.execute("SET MODE PostgreSQL");
        jdbc.execute("CREATE TABLE payments (payment_reference VARCHAR(64) PRIMARY KEY)");
        jdbc.update("INSERT INTO payments (payment_reference) VALUES (?)", "PAY-1");

        new ResourceDatabasePopulator(new ClassPathResource(
                "db/migration/V2026121304__create_payment_notification_recipients.sql"
        )).execute(database);

        recipients = new JdbcPaymentNotificationRecipients(jdbc);
    }

    @AfterEach
    void tearDown() {
        database.shutdown();
    }

    @Test
    void findsRegisteredCustomerChannelsByOriginalPaymentReference() {
        var customer = new Recipient("01000000001", "app-token", false);

        recipients.record("PAY-1", customer);
        recipients.record("PAY-1", customer);

        assertEquals(Optional.of(customer), recipients.findByPaymentReference("PAY-1"));
        assertEquals(Optional.empty(), recipients.findByPaymentReference("PAY-OTHER"));
    }

    @Test
    void guestPaymentStoresOnlyTheGuestMobileNumber() {
        recipients.record("PAY-1", new Recipient("01000000002", "agent-token", true));

        assertEquals(
                Optional.of(new Recipient("01000000002", null, true)),
                recipients.findByPaymentReference("PAY-1")
        );
    }

    @Test
    void replayCannotRedirectAnExistingPaymentNotification() {
        var original = new Recipient("01000000001", "original-token", false);
        recipients.record("PAY-1", original);

        assertThrows(IllegalStateException.class, () ->
                recipients.record("PAY-1", new Recipient("01000000002", "other-token", false)));

        assertEquals(Optional.of(original), recipients.findByPaymentReference("PAY-1"));
    }
}