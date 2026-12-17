package com.paylink.paylink.integration;

import com.paylink.paylink.corepayment.domain.PaymentStatus;
import com.paylink.paylink.integration.api.ReconciliationController;
import com.paylink.paylink.integration.service.DailyReconciliationService;
import com.paylink.paylink.integration.service.DailyReconciliationService.Finding;
import com.paylink.paylink.integration.service.DailyReconciliationService.Report;
import com.paylink.paylink.integration.service.DailyReconciliationService.SettlementOutcome;
import com.paylink.paylink.integration.service.ReconciliationSettlementService;
import com.paylink.paylink.shared.audit.PaymentAuditService;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Set;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ReconciliationControllerTest {

    private final ReconciliationSettlementService reconciliationService = mock(ReconciliationSettlementService.class);
    private final PaymentAuditService auditService = mock(PaymentAuditService.class);
    private final MockMvc mvc = MockMvcBuilders
            .standaloneSetup(new ReconciliationController(reconciliationService, auditService))
            .build();

    @Test
    void staffRunsReconciliationAndReceivesFlaggedDiscrepancies() throws Exception {
        LocalDate day = LocalDate.of(2026, 12, 17);
        var file = new DailyReconciliationService.SettlementFile("ELECTRO_CO", day, true, Set.of("PAY-FAILED-1"));
        var report = new Report(
                "ELECTRO_CO",
                day,
                true,
                List.of(new Finding("PAY-FAILED-1", PaymentStatus.FAILED, SettlementOutcome.RECEIVED, DailyReconciliationService.Recommendation.REVIEW))
        );
        when(reconciliationService.reconcileAndSettle(file, ZoneId.of("Africa/Cairo"))).thenReturn(report);

        MockHttpSession session = new MockHttpSession();
        session.setAttribute("staffActor", "support");

        mvc.perform(post("/api/support/reconciliation/run")
                        .session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "billerCode": "ELECTRO_CO",
                                  "businessDate": "2026-12-17",
                                  "complete": true,
                                  "receivedReferences": ["PAY-FAILED-1"]
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.billerCode").value("ELECTRO_CO"))
                .andExpect(jsonPath("$.findings[0].paymentReference").value("PAY-FAILED-1"))
                .andExpect(jsonPath("$.findings[0].recommendation").value("REVIEW"));

        verify(auditService).recordStaffAction(
                "RUN_RECONCILIATION", "support", "BILLER", "ELECTRO_CO",
                "Reconciled 2026-12-17 (complete=true, findings=1)");
    }

    @Test
    void rejectsNonStaffCaller() throws Exception {
        mvc.perform(post("/api/support/reconciliation/run")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"billerCode\":\"ELECTRO_CO\",\"complete\":true}"))
                .andExpect(status().isForbidden());
    }
}
