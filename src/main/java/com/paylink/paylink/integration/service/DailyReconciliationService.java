package com.paylink.paylink.integration.service;

import com.paylink.paylink.corepayment.domain.PaymentStatus;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;

@Service
public class DailyReconciliationService {

    public enum SettlementOutcome {
        RECEIVED,
        ABSENT_FROM_COMPLETE_FILE,
        ABSENT_FROM_INCOMPLETE_FILE
    }

    public enum Recommendation {
        REVIEW,
        CONFIRM_UNKNOWN,
        RESOLVE_NON_RECEIPT,
        KEEP_UNKNOWN
    }

    public record PaymentRecord(
            String billerCode,
            LocalDate businessDate,
            String paymentReference,
            PaymentStatus status
    ) {
        public PaymentRecord {
            requireText(billerCode, "billerCode");
            Objects.requireNonNull(businessDate, "businessDate");
            requireText(paymentReference, "paymentReference");
            Objects.requireNonNull(status, "status");
        }
    }

    // The caller marks the file complete only after verifying its coverage
    // for this biller and business date.
    public record SettlementFile(
            String billerCode,
            LocalDate businessDate,
            boolean complete,
            Set<String> receivedReferences
    ) {
        public SettlementFile {
            requireText(billerCode, "billerCode");
            Objects.requireNonNull(businessDate, "businessDate");
            receivedReferences = Set.copyOf(receivedReferences);
            for (String reference : receivedReferences) {
                requireText(reference, "settlement paymentReference");
            }
        }
    }

    // paylinkStatus is null when only the biller has a record.
    public record Finding(
            String paymentReference,
            PaymentStatus paylinkStatus,
            SettlementOutcome settlementOutcome,
            Recommendation recommendation
    ) {}

    public record Report(
            String billerCode,
            LocalDate businessDate,
            boolean completeFile,
            List<Finding> findings
    ) {
        public Report {
            findings = List.copyOf(findings);
        }
    }

    public Report reconcile(SettlementFile file, List<PaymentRecord> payments) {
        Objects.requireNonNull(file, "file");
        Objects.requireNonNull(payments, "payments");

        var findings = new ArrayList<Finding>();
        var matchedReferences = new HashSet<String>();

        for (PaymentRecord payment : payments) {
            if (!file.billerCode().equals(payment.billerCode())
                    || !file.businessDate().equals(payment.businessDate())) {
                continue;
            }

            String reference = payment.paymentReference();
            if (!matchedReferences.add(reference)) {
                throw new IllegalArgumentException(
                        "Duplicate PayLink payment reference in reporting period: " + reference
                );
            }

            boolean received = file.receivedReferences().contains(reference);
            Finding finding = compare(payment, received, file.complete());
            if (finding != null) {
                findings.add(finding);
            }
        }

        for (String reference : new TreeSet<>(file.receivedReferences())) {
            if (!matchedReferences.contains(reference)) {
                findings.add(new Finding(
                        reference, null, SettlementOutcome.RECEIVED, Recommendation.REVIEW
                ));
            }
        }

        findings.sort(java.util.Comparator.comparing(Finding::paymentReference));

        return new Report(
                file.billerCode(), file.businessDate(), file.complete(), findings
        );
    }

    private Finding compare(PaymentRecord payment, boolean received, boolean complete) {
        String reference = payment.paymentReference();
        PaymentStatus status = payment.status();

        if (received) {
            if (status == PaymentStatus.COMPLETED) {
                return null;
            }

            Recommendation recommendation = status == PaymentStatus.UNKNOWN
                    ? Recommendation.CONFIRM_UNKNOWN
                    : Recommendation.REVIEW;

            return new Finding(reference, status, SettlementOutcome.RECEIVED, recommendation);
        }

        if (status == PaymentStatus.UNKNOWN) {
            if (complete) {
                return new Finding(
                        reference, status,
                        SettlementOutcome.ABSENT_FROM_COMPLETE_FILE,
                        Recommendation.RESOLVE_NON_RECEIPT
                );
            }

            return new Finding(
                    reference, status,
                    SettlementOutcome.ABSENT_FROM_INCOMPLETE_FILE,
                    Recommendation.KEEP_UNKNOWN
            );
        }

        if (complete && status == PaymentStatus.COMPLETED) {
            return new Finding(
                    reference, status,
                    SettlementOutcome.ABSENT_FROM_COMPLETE_FILE,
                    Recommendation.REVIEW
            );
        }

        return null;
    }

    private static void requireText(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(field + " is required");
        }
    }
}