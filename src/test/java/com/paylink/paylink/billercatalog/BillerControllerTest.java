package com.paylink.paylink.billercatalog;

import com.paylink.paylink.billercatalog.api.BillerAdminController;
import com.paylink.paylink.billercatalog.api.BillerCatalogController;
import com.paylink.paylink.billercatalog.api.BillerCatalogExceptionHandler;
import com.paylink.paylink.billercatalog.domain.Biller;
import com.paylink.paylink.billercatalog.domain.ServiceCategory;
import com.paylink.paylink.billercatalog.dto.BillInquiryResponse;
import com.paylink.paylink.billercatalog.dto.DailyReportResponse;
import com.paylink.paylink.billercatalog.service.BillInquiryService;
import com.paylink.paylink.billercatalog.service.BillerCatalogService;
import com.paylink.paylink.billercatalog.service.FeeService;
import com.paylink.paylink.billercatalog.service.ReportingService;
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
import java.util.List;
import java.util.NoSuchElementException;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class BillerControllerTest {

    @Mock
    private BillerCatalogService catalogService;

    @Mock
    private BillInquiryService inquiryService;

    @Mock
    private FeeService feeService;

    @Mock
    private ReportingService reportingService;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        BillerCatalogController catalogController = new BillerCatalogController(catalogService, inquiryService, feeService);
        BillerAdminController adminController = new BillerAdminController(catalogService, feeService, reportingService);
        mockMvc = MockMvcBuilders.standaloneSetup(catalogController, adminController)
                .setControllerAdvice(new BillerCatalogExceptionHandler())
                .build();
    }

    @Test
    void listBillers_returnsActiveBillers() throws Exception {
        when(catalogService.listActiveBillers()).thenReturn(List.of(
                new Biller("ELECTRO_CO", "ElectroCo", ServiceCategory.ELECTRICITY, true)
        ));

        mockMvc.perform(get("/api/billers"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].code").value("ELECTRO_CO"));
    }

    @Test
    void inquireBill_returnsQuoteResponse() throws Exception {
        UUID serviceId = UUID.randomUUID();
        when(inquiryService.inquire(eq(serviceId), any())).thenReturn(
                new BillInquiryResponse(
                        "ELECTRO_CO", serviceId, "Electricity Postpaid",
                        "MTR-100", new BigDecimal("200.00"), new BigDecimal("3.00"),
                        new BigDecimal("203.00"), false
                )
        );

        String body = """
                {
                  "serviceId": "%s",
                  "fields": { "meterNumber": "MTR-100" }
                }
                """.formatted(serviceId);

        mockMvc.perform(post("/api/billers/inquire")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalAmount").value(203.00));
    }

    @Test
    void inquireBill_unknownService_returns404() throws Exception {
        UUID serviceId = UUID.randomUUID();
        when(inquiryService.inquire(eq(serviceId), any())).thenThrow(new NoSuchElementException("Service not found"));

        String body = """
                {
                  "serviceId": "%s",
                  "fields": { "meterNumber": "MTR-100" }
                }
                """.formatted(serviceId);

        mockMvc.perform(post("/api/billers/inquire")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isNotFound());
    }

    @Test
    void dailyReport_returnsReportJson() throws Exception {
        LocalDate date = LocalDate.of(2026, 12, 1);
        when(reportingService.generateDailyReport(date)).thenReturn(
                new DailyReportResponse(date, 10L, new BigDecimal("1000.00"),
                        new BigDecimal("25.00"), new BigDecimal("5.00"), new BigDecimal("20.00"))
        );

        mockMvc.perform(get("/api/admin/billers/reports/daily").param("date", "2026-12-01"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.successfulTransactionCount").value(10))
                .andExpect(jsonPath("$.netPlatformRevenue").value(20.00));
    }
}
