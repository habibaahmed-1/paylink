package com.paylink.paylink.integration.service;

import com.paylink.paylink.integration.ports.BillerOutcome;
import com.paylink.paylink.integration.repository.ReconciliationPaymentReader;
import com.paylink.paylink.integration.service.DailyReconciliationService.Finding;
import com.paylink.paylink.integration.service.DailyReconciliationService.Report;
import com.paylink.paylink.integration.service.DailyReconciliationService.SettlementFile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.ZoneId;

@Service
public class ReconciliationSettlementService {

    private final ReconciliationPaymentReader reader;
    private final DailyReconciliationService reconciliation;
    private final PaymentRecheckSettlement settlement;

    public ReconciliationSettlementService(
            ReconciliationPaymentReader reader,
            DailyReconciliationService reconciliation,
            PaymentRecheckSettlement settlement
    ) {
        this.reader = reader;
        this.reconciliation = reconciliation;
        this.settlement = settlement;
    }

    @Transactional
    public Report reconcileAndSettle(SettlementFile file, ZoneId reportingZone) {
        var payments = reader.findForReportingDay(
                file.billerCode(),
                file.businessDate(),
                reportingZone
        );
        Report report = reconciliation.reconcile(file, payments);

        for (Finding finding : report.findings()) {
            switch (finding.recommendation()) {
                case CONFIRM_UNKNOWN -> settlement.applyReconciliation(
                        finding.paymentReference(),
                        new BillerOutcome(BillerOutcome.Kind.CONFIRMED, null, null, null)
                );
                case RESOLVE_NON_RECEIPT -> settlement.applyReconciliation(
                        finding.paymentReference(),
                        new BillerOutcome(
                                BillerOutcome.Kind.REFUSED,
                                null,
                                "SETTLEMENT_NON_RECEIPT",
                                "The biller did not receive the payment."
                        )
                );
                case KEEP_UNKNOWN, REVIEW -> {
                    // Keep the finding in the report without moving funds.
                }
            }
        }

        return report;
    }
}