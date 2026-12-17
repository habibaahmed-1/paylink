package com.paylink.paylink.integration.api;

import com.paylink.paylink.integration.service.DailyReconciliationService.Report;
import com.paylink.paylink.integration.service.DailyReconciliationService.SettlementFile;
import com.paylink.paylink.integration.service.ReconciliationSettlementService;
import com.paylink.paylink.shared.audit.PaymentAuditService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Set;

@RestController
@RequestMapping("/api/support/reconciliation")
public class ReconciliationController {

    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Africa/Cairo");

    private final ReconciliationSettlementService reconciliationService;
    private final PaymentAuditService auditService;

    public ReconciliationController(
            ReconciliationSettlementService reconciliationService,
            PaymentAuditService auditService) {
        this.reconciliationService = reconciliationService;
        this.auditService = auditService;
    }

    public record RunReconciliationRequest(
            String billerCode,
            LocalDate businessDate,
            boolean complete,
            Set<String> receivedReferences
    ) {
    }

    @Transactional
    @PostMapping("/run")
    public Report runReconciliation(
            @RequestBody RunReconciliationRequest body,
            HttpServletRequest request) {
        String actor = requireStaff(request);
        if (body == null || body.billerCode() == null || body.billerCode().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "billerCode is required");
        }

        LocalDate date = body.businessDate() != null ? body.businessDate() : LocalDate.now(BUSINESS_ZONE);
        Set<String> references = body.receivedReferences() != null ? body.receivedReferences() : Set.of();

        SettlementFile file = new SettlementFile(body.billerCode().strip(), date, body.complete(), references);
        Report report = reconciliationService.reconcileAndSettle(file, BUSINESS_ZONE);

        auditService.recordStaffAction(
                "RUN_RECONCILIATION",
                actor,
                "BILLER",
                file.billerCode(),
                "Reconciled " + date + " (complete=" + body.complete() + ", findings=" + report.findings().size() + ")"
        );
        return report;
    }

    private static String requireStaff(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session == null
                || !(session.getAttribute("staffActor") instanceof String actor)
                || actor.isBlank()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Staff privileges required");
        }
        return actor;
    }
}
