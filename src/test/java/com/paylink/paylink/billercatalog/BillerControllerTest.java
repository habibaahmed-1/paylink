package com.paylink.paylink.billercatalog;

import com.paylink.paylink.billercatalog.api.*;
import com.paylink.paylink.billercatalog.domain.*;
import com.paylink.paylink.billercatalog.dto.*;
import com.paylink.paylink.billercatalog.service.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@ExtendWith(MockitoExtension.class)
class BillerControllerTest {

    @Mock private BillerCatalogService catalogService;
    @Mock private BillInquiryService inquiryService;
    @Mock private FeeService feeService;
    @Mock private ReportingService reportingService;
    @Mock private SystemLimitService limitService;
    @Mock private CatalogAuditService auditService;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(
                        new BillerCatalogController(catalogService, inquiryService, feeService),
                        new BillerAdminController(catalogService, feeService, reportingService,
                                limitService, auditService))
                .setControllerAdvice(new BillerCatalogExceptionHandler())
                .addMappedInterceptors(new String[]{"/api/admin/**"}, new AdminRoleInterceptor())
                .build();
    }

    @Test
    void listBillers_returnsActiveBillers() throws Exception {
        when(catalogService.listActiveBillers()).thenReturn(List.of(
                new Biller("ELECTRO_CO", "ElectroCo", ServiceCategory.ELECTRICITY, true)));

        mockMvc.perform(get("/api/billers"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].code").value("ELECTRO_CO"));
    }

    @Test
    void inquireBill_returnsStringAmounts() throws Exception {
        UUID serviceId = UUID.randomUUID();
        when(inquiryService.inquire(eq(serviceId), any())).thenReturn(new BillInquiryResponse(
                "ELECTRO_CO", serviceId, "Electricity Postpaid", "MTR-100",
                new BigDecimal("200.00"), new BigDecimal("2.50"), new BigDecimal("202.50"), false));

        mockMvc.perform(post("/api/billers/inquire")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"serviceId\":\"" + serviceId + "\",\"fields\":{\"meterNumber\":\"MTR-100\"}}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalAmount").value("202.50"));
    }

    @Test
    void inquireBill_unknownService_returns404() throws Exception {
        UUID serviceId = UUID.randomUUID();
        when(inquiryService.inquire(eq(serviceId), any()))
                .thenThrow(new NoSuchElementException("Service not found"));

        mockMvc.perform(post("/api/billers/inquire")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"serviceId\":\"" + serviceId + "\",\"fields\":{\"meterNumber\":\"MTR-100\"}}"))
                .andExpect(status().isNotFound());
    }

    @Test
    void dailyReport_withoutAdminHeader_returns403() throws Exception {
        mockMvc.perform(get("/api/admin/billers/reports/daily").param("date", "2026-12-01"))
                .andExpect(status().isForbidden());
    }

    @Test
    void dailyReport_returnsReportAndRecordsAudit() throws Exception {
        LocalDate date = LocalDate.of(2026, 12, 1);
        when(reportingService.generateDailyReport(date)).thenReturn(new DailyReportResponse(
                date, 10L, new BigDecimal("1000.00"), new BigDecimal("25.00"),
                new BigDecimal("5.00"), new BigDecimal("20.00"), Map.of("ELECTRO_CO", 2L)));

        mockMvc.perform(get("/api/admin/billers/reports/daily")
                        .header("X-Admin-Role", "ADMIN")
                        .param("date", "2026-12-01"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.netPlatformRevenue").value("20.00"))
                .andExpect(jsonPath("$.failuresByBiller.ELECTRO_CO").value(2));

        verify(auditService).record(eq("ADMIN"), eq("VIEW_DAILY_REPORT"), eq("2026-12-01"), any());
    }

    @Test
    void updateLimitsAndPromotion_recordAuditLogs() throws Exception {
        when(limitService.updateLimits(any())).thenReturn(SystemLimitConfig.defaults());
        when(catalogService.updateBillerPromotion(eq("ELECTRO_CO"), any(), any()))
                .thenReturn(new Biller("ELECTRO_CO", "ElectroCo", ServiceCategory.ELECTRICITY, true));

        mockMvc.perform(put("/api/admin/billers/limits")
                        .header("X-Admin-Role", "ADMIN")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"dailyLimitBasic\":5000,\"dailyLimitVerified\":30000,\"minPaymentAmount\":5,\"maxPaymentAmount\":10000,\"velocityMaxPayments\":5,\"velocityWindowSeconds\":60,\"velocityBlockMinutes\":10}"))
                .andExpect(status().isOk());

        mockMvc.perform(patch("/api/admin/billers/ELECTRO_CO/promotion")
                        .header("X-Admin-Role", "ADMIN"))
                .andExpect(status().isOk());

        verify(auditService).record("ADMIN", "UPDATE_LIMITS", "DEFAULT", "Limits changed");
        verify(auditService).record("ADMIN", "UPDATE_PROMOTION", "ELECTRO_CO", "Promotion changed");
    }
}
