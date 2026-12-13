package com.paylink.paylink.integration;

import com.paylink.paylink.corepayment.domain.PaymentStatus;
import com.paylink.paylink.integration.ports.PaymentNotificationRecipientLookup;
import com.paylink.paylink.integration.service.PaymentNotificationListener;
import com.paylink.paylink.integration.service.PaymentNotificationListener.PaymentStatusChanged;
import com.paylink.paylink.integration.service.PaymentNotificationService;
import com.paylink.paylink.integration.service.PaymentNotificationService.Recipient;
import com.paylink.paylink.shared.events.PaymentOutcomeNotification.Rechecked;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabase;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabaseBuilder;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabaseType;
import org.springframework.transaction.event.TransactionalEventListenerFactory;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.Optional;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

class PaymentNotificationListenerTest {

    private static final String REF = "PAY-NOTIFY-001";

    private final PaymentNotificationRecipientLookup recipients =
            mock(PaymentNotificationRecipientLookup.class);
    private final PaymentNotificationService notifications =
            mock(PaymentNotificationService.class);
    private final Recipient customer = new Recipient("01000000001", "push-token", false);

    private AnnotationConfigApplicationContext context;
    private EmbeddedDatabase database;
    private TransactionTemplate transactions;

    @BeforeEach
    void setUp() {
        database = new EmbeddedDatabaseBuilder()
                .generateUniqueName(true)
                .setType(EmbeddedDatabaseType.H2)
                .build();

        transactions = new TransactionTemplate(new DataSourceTransactionManager(database));

        context = new AnnotationConfigApplicationContext();
        context.registerBean(TransactionalEventListenerFactory.class);
        context.registerBean("paymentListener", Object.class,
                () -> new PaymentNotificationListener(recipients, notifications));
        context.refresh();
        context.getBean("paymentListener");
    }

    @AfterEach
    void tearDown() {
        context.close();
        database.shutdown();
    }

    @Test
    void sendsCompletionOnlyAfterCommit() {
        when(recipients.findByPaymentReference(REF)).thenReturn(Optional.of(customer));

        transactions.executeWithoutResult(tx -> {
            context.publishEvent(new PaymentStatusChanged(REF, PaymentStatus.COMPLETED, null));
            verifyNoInteractions(recipients, notifications);
        });

        verify(notifications).notifyCustomer(REF, PaymentStatus.COMPLETED, null, customer);
        verifyNoMoreInteractions(notifications);
    }

    @Test
    void rollbackDoesNotNotifyTheCustomer() {
        transactions.executeWithoutResult(tx -> {
            context.publishEvent(new PaymentStatusChanged(REF, PaymentStatus.FAILED, "OVERPAYMENT"));
            tx.setRollbackOnly();
        });

        verifyNoInteractions(recipients, notifications);
    }

    @Test
    void passesTheFailureReasonToTheNotificationService() {
        when(recipients.findByPaymentReference(REF)).thenReturn(Optional.of(customer));

        transactions.executeWithoutResult(tx ->
                context.publishEvent(new PaymentStatusChanged(
                        REF, PaymentStatus.FAILED, "OVERPAYMENT")));

        verify(notifications).notifyCustomer(REF, PaymentStatus.FAILED, "OVERPAYMENT", customer);
    }

    @Test
    void sentToBillerDoesNotTriggerAnOutcomeNotification() {
        transactions.executeWithoutResult(tx ->
                context.publishEvent(new PaymentStatusChanged(
                        REF, PaymentStatus.SENT_TO_BILLER, null)));

        verifyNoInteractions(recipients, notifications);
    }

    @Test
    void dispatchesARecheckOutcomeOnlyAfterCommit() {
        when(recipients.findByPaymentReference(REF)).thenReturn(Optional.of(customer));

        transactions.executeWithoutResult(tx -> {
            context.publishEvent(new Rechecked(REF, PaymentStatus.COMPLETED, null));
            verifyNoInteractions(recipients, notifications);
        });

        verify(notifications).notifyCustomer(REF, PaymentStatus.COMPLETED, null, customer);
        verifyNoMoreInteractions(notifications);
    }
}