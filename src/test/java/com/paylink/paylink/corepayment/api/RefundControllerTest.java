package com.paylink.paylink.corepayment.api;

import com.paylink.paylink.corepayment.domain.RefundRequest;
import com.paylink.paylink.corepayment.service.RefundRequestService;
import com.paylink.paylink.corepayment.service.RefundResult;
import com.paylink.paylink.shared.audit.PaymentAuditService;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.math.BigDecimal;
import java.time.Instant;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class RefundControllerTest {

    private final RefundRequestService refundService = mock(RefundRequestService.class);
    private final PaymentAuditService auditService = mock(PaymentAuditService.class);
    private final MockMvc mvc = MockMvcBuilders
            .standaloneSetup(new RefundController(refundService, auditService))
            .build();

    @Test
    void customerRequestsRefundForCompletedPayment() throws Exception {
        RefundRequest created = new RefundRequest(
                "RF-100", "PAY-100", 7L, new BigDecimal("352.50"), "Wrong meter", Instant.parse("2026-12-17T10:00:00Z"));
        when(refundService.requestCompletedRefund("PAY-100", 7L, "Wrong meter"))
                .thenReturn(RefundResult.ok(created));

        mvc.perform(post("/api/payments/PAY-100/refunds")
                        .header("X-Customer-Id", "7")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Wrong meter\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.refundReference").value("RF-100"))
                .andExpect(jsonPath("$.status").value("PENDING"));
    }

    @Test
    void supportApprovesRefundAndAuditsAction() throws Exception {
        RefundRequest approved = new RefundRequest(
                "RF-100", "PAY-100", 7L, new BigDecimal("352.50"), "Wrong meter", Instant.parse("2026-12-17T10:00:00Z"));
        approved.approve("support", Instant.parse("2026-12-17T10:05:00Z"));
        when(refundService.approveRefund("RF-100", "support")).thenReturn(RefundResult.ok(approved));

        MockHttpSession session = new MockHttpSession();
        session.setAttribute("staffActor", "support");

        mvc.perform(post("/api/support/refunds/RF-100/approve").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"))
                .andExpect(jsonPath("$.decidedBy").value("support"));

        verify(auditService).recordStaffAction(
                "APPROVE_REFUND", "support", "REFUND_REQUEST", "RF-100",
                "Approved refund for payment PAY-100");
    }

    @Test
    void approveWithoutStaffSessionIsForbidden() throws Exception {
        mvc.perform(post("/api/support/refunds/RF-100/approve"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(refundService, auditService);
    }
}
