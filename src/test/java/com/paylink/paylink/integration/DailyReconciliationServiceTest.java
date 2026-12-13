package com.paylink.paylink.integration;

import com.paylink.paylink.corepayment.domain.PaymentStatus;
import com.paylink.paylink.integration.service.DailyReconciliationService;
import com.paylink.paylink.integration.service.DailyReconciliationService.Finding;
import com.paylink.paylink.integration.service.DailyReconciliationService.PaymentRecord;
import com.paylink.paylink.integration.service.DailyReconciliationService.SettlementFile;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import static com.paylink.paylink.integration.service.DailyReconciliationService.Recommendation.*;
import static com.paylink.paylink.integration.service.DailyReconciliationService.SettlementOutcome.*;
import static org.junit.jupiter.api.Assertions.*;

class DailyReconciliationServiceTest {

    private static final String BILLER = "TOPUP_NET";
    private static final String REF = "PAY-3001";
    private static final LocalDate DAY = LocalDate.of(2026, 12, 12);

    private final DailyReconciliationService service = new DailyReconciliationService();

    private PaymentRecord payment(PaymentStatus status) {
        return new PaymentRecord(BILLER, DAY, REF, status);
    }

    private SettlementFile file(boolean complete, String... received) {
        return new SettlementFile(BILLER, DAY, complete, Set.of(received));
    }

    @Test
    void matchingRecordsProduceReportWithNoDiscrepancies() {
        var report = service.reconcile(
                file(true, REF),
                List.of(payment(PaymentStatus.COMPLETED))
        );

        assertEquals(BILLER, report.billerCode());
        assertEquals(DAY, report.businessDate());
        assertTrue(report.completeFile());
        assertTrue(report.findings().isEmpty());
    }

    @Test
    void receivedPaymentRecordedAsFailedIsFlaggedForReview() {
        var report = service.reconcile(
                file(true, REF),
                List.of(payment(PaymentStatus.FAILED))
        );

        assertEquals(
                List.of(new Finding(REF, PaymentStatus.FAILED, RECEIVED, REVIEW)),
                report.findings()
        );
    }

    @Test
    void receivedUnknownPaymentIsRecommendedForConfirmation() {
        var report = service.reconcile(
                file(true, REF),
                List.of(payment(PaymentStatus.UNKNOWN))
        );

        assertEquals(
                List.of(new Finding(REF, PaymentStatus.UNKNOWN, RECEIVED, CONFIRM_UNKNOWN)),
                report.findings()
        );
    }

    @Test
    void completeFileEstablishesNonReceiptOnlyForCoveredBillerAndDate() {
        var otherBiller = new PaymentRecord(
                "ELECTRO_CO", DAY, "PAY-OTHER-BILLER", PaymentStatus.UNKNOWN
        );
        var otherDate = new PaymentRecord(
                BILLER, DAY.minusDays(1), "PAY-YESTERDAY", PaymentStatus.UNKNOWN
        );

        var report = service.reconcile(
                file(true),
                List.of(payment(PaymentStatus.UNKNOWN), otherBiller, otherDate)
        );

        assertEquals(
                List.of(new Finding(
                        REF, PaymentStatus.UNKNOWN,
                        ABSENT_FROM_COMPLETE_FILE, RESOLVE_NON_RECEIPT
                )),
                report.findings()
        );
    }

    @Test
    void missingFromIncompleteFileKeepsPaymentUnknown() {
        var report = service.reconcile(
                file(false),
                List.of(payment(PaymentStatus.UNKNOWN))
        );

        assertFalse(report.completeFile());
        assertEquals(
                List.of(new Finding(
                        REF, PaymentStatus.UNKNOWN,
                        ABSENT_FROM_INCOMPLETE_FILE, KEEP_UNKNOWN
                )),
                report.findings()
        );
    }
}