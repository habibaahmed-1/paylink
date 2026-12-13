package com.paylink.paylink.corepayment.api;

import com.paylink.paylink.corepayment.service.DailyLimitUsage;
import com.paylink.paylink.corepayment.service.DailyLimitUsageService;
import com.paylink.paylink.corepayment.service.PaymentQueryService;
import com.paylink.paylink.corepayment.service.PaymentSummary;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.math.BigDecimal;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class PaymentInsightsControllerTest {

    private final PaymentQueryService query = mock(PaymentQueryService.class);
    private final DailyLimitUsageService usage = mock(DailyLimitUsageService.class);
    private final MockMvc mvc = MockMvcBuilders
            .standaloneSetup(new PaymentInsightsController(query, usage))
            .build();

    @Test
    void returnsThePaymentSummary() throws Exception {
        when(query.getPaymentSummary(1L, 7L)).thenReturn(
                new PaymentSummary(1L, 5, 2, new BigDecimal("150.00"), 1, 1, 1));

        mvc.perform(get("/api/wallets/1/payments/summary").header("X-Customer-Id", "7"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.totalCount").value(5))
                .andExpect(jsonPath("$.data.completedCount").value(2));
    }

    @Test
    void returnsTheDailyLimitUsage() throws Exception {
        when(usage.getDailyLimitUsage(7L, 1L)).thenReturn(new DailyLimitUsage(
                new BigDecimal("1200.00"), new BigDecimal("5000"), new BigDecimal("3800.00")));

        mvc.perform(get("/api/wallets/1/daily-limit-usage").header("X-Customer-Id", "7"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.remaining").value(3800.00));
    }

    @Test
    void anUnknownCustomerGets404() throws Exception {
        when(usage.getDailyLimitUsage(7L, 1L)).thenThrow(new IllegalArgumentException("Customer not found"));

        mvc.perform(get("/api/wallets/1/daily-limit-usage").header("X-Customer-Id", "7"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("CUSTOMER_NOT_FOUND"));
    }

    @Test
    void bothEndpointsNeedACustomer() throws Exception {
        mvc.perform(get("/api/wallets/1/payments/summary")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/wallets/1/daily-limit-usage")).andExpect(status().isUnauthorized());
    }
}