package com.paylink.paylink.integration.notification;

import com.paylink.paylink.corepayment.domain.PaymentStatus;
import com.paylink.paylink.integration.service.PaymentNotificationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import static com.paylink.paylink.integration.notification.NotificationTransport.Channel.EMAIL;
import static com.paylink.paylink.integration.notification.NotificationTransport.Channel.PUSH;
import static com.paylink.paylink.integration.notification.NotificationTransport.Channel.SMS;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class NotificationRetryServiceTest {

    private final NotificationTransport transport = mock(NotificationTransport.class);
    private final Clock clock = mock(Clock.class);

    private long nowMillis;
    private JdbcTemplate jdbc;
    private DataSourceTransactionManager manager;
    private NotificationRetryService retries;

    @BeforeEach
    void setUp() {
        var dataSource = new DriverManagerDataSource(
                "jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
                "sa",
                ""
        );

        var migration = new ClassPathResource(
                "db/migration/V2026121201__notification_delivery.sql"
        );
        new ResourceDatabasePopulator(migration).execute(dataSource);

        jdbc = new JdbcTemplate(dataSource);
        manager = new DataSourceTransactionManager(dataSource);

        when(clock.millis()).thenAnswer(invocation -> nowMillis);
        when(clock.instant()).thenAnswer(invocation -> Instant.ofEpochMilli(nowMillis));

        retries = newService();
    }

    private NotificationRetryService newService() {
        return new NotificationRetryService(
                jdbc, manager, transport, clock, Duration.ofMinutes(1)
        );
    }

    private void advanceOneMinuteAndProcess() {
        nowMillis += 60_000;
        retries.processDue();
    }

    private void assertStored(int expectedAttempts, String expectedStatus) {
        assertEquals(
                Integer.valueOf(expectedAttempts),
                jdbc.queryForObject(
                        "SELECT attempt_count FROM notification_delivery", Integer.class)
        );
        assertEquals(
                expectedStatus,
                jdbc.queryForObject(
                        "SELECT delivery_status FROM notification_delivery", String.class)
        );
    }

    @Test
    void firstAttemptSuccessIsNeverRetried() {
        when(transport.send(any(), eq(SMS), eq("0101"), eq("completed")))
                .thenReturn(true);

        assertTrue(retries.sendNew(SMS, "0101", "completed"));
        advanceOneMinuteAndProcess();

        assertStored(1, "DELIVERED");
        verify(transport).send(any(), eq(SMS), eq("0101"), eq("completed"));
    }

    @Test
    void retriesTheStoredEmailWithTheSameDeliveryIdAfterServiceRestart() {
        when(transport.send(any(), eq(EMAIL), eq("customer@example.test"), eq("receipt")))
                .thenThrow(new IllegalStateException("Provider unavailable"))
                .thenReturn(true);

        assertFalse(retries.sendNew(EMAIL, "customer@example.test", "receipt"));
        UUID deliveryId = jdbc.queryForObject(
                "SELECT delivery_id FROM notification_delivery", UUID.class
        );

        retries = newService();
        retries.processDue();
        assertStored(1, "PENDING");

        advanceOneMinuteAndProcess();
        advanceOneMinuteAndProcess();

        assertStored(2, "DELIVERED");
        verify(transport, times(2))
                .send(deliveryId, EMAIL, "customer@example.test", "receipt");
    }

    @Test
    void stopsWhenTheThirdRetrySucceeds() {
        when(transport.send(any(), eq(SMS), eq("0101"), eq("receipt")))
                .thenReturn(false, false, false, true);

        retries.sendNew(SMS, "0101", "receipt");

        for (int minute = 0; minute < 5; minute++) {
            advanceOneMinuteAndProcess();
        }

        assertStored(4, "DELIVERED");
        verify(transport, times(4)).send(any(), eq(SMS), eq("0101"), eq("receipt"));
    }

    @Test
    void marksSmsUndeliveredAfterFourFailuresAndDoesNotRepeatSuccessfulPush() {
        when(transport.send(any(), eq(SMS), anyString(), anyString()))
                .thenReturn(false);
        when(transport.send(any(), eq(PUSH), eq("test-token"), anyString()))
                .thenReturn(true);

        var notifications = new PaymentNotificationService((channel, destination, message) ->
                retries.sendNew(
                        NotificationTransport.Channel.valueOf(channel.name()),
                        destination,
                        message
                )
        );

        notifications.notifyCustomer(
                "PAY-3001",
                PaymentStatus.COMPLETED,
                null,
                new PaymentNotificationService.Recipient("0101", "test-token", false)
        );

        for (int minute = 0; minute < 5; minute++) {
            advanceOneMinuteAndProcess();
        }

        assertStored(4, "UNDELIVERED");
        verify(transport, times(4)).send(any(), eq(SMS), eq("0101"), anyString());
        verify(transport).send(any(), eq(PUSH), eq("test-token"), anyString());
    }
}