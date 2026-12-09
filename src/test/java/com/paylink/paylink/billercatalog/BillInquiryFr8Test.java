package com.paylink.paylink.billercatalog;

import com.paylink.paylink.billercatalog.domain.BillerServiceItem;
import com.paylink.paylink.billercatalog.dto.BillInquiryResponse;
import com.paylink.paylink.billercatalog.fee.PercentageFeeStrategy;
import com.paylink.paylink.billercatalog.service.BillInquiryService;
import com.paylink.paylink.billercatalog.service.BillerCatalogService;
import com.paylink.paylink.integration.ports.BillerAdapter;
import com.paylink.paylink.integration.ports.BillerBill;
import com.paylink.paylink.integration.ports.BillerInquiry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BillInquiryFr8Test {

    @Mock
    private BillerCatalogService catalogService;

    @Mock
    private BillerAdapter electroAdapter;

    private BillInquiryService billInquiryService;

    @BeforeEach
    void setUp() {
        billInquiryService = new BillInquiryService(catalogService, List.of(electroAdapter));
    }

    @Test
    void fr8_validInquiry_callsIntegrationAdapterAndCalculatesFees() {
        UUID serviceId = UUID.randomUUID();
        BillerServiceItem service = new BillerServiceItem(
                serviceId, "ELECTROCO", "Electricity Bill", "meterNumber",
                new BigDecimal("5.00"), new BigDecimal("10000.00"), true
        );
        Map<String, String> fields = Map.of("meterNumber", "1001");

        when(catalogService.getActiveService(serviceId)).thenReturn(service);
        when(electroAdapter.billerCode()).thenReturn("ELECTROCO");
        when(electroAdapter.inquire(new BillerInquiry(serviceId, fields)))
                .thenReturn(new BillerBill("1001", new BigDecimal("200.00")));

        PercentageFeeStrategy twoPercent = new PercentageFeeStrategy(
                new BigDecimal("0.02"), new BigDecimal("1.00")
        );

        BillInquiryResponse response = billInquiryService.inquire(serviceId, fields, twoPercent);

        assertEquals("ELECTROCO", response.billerCode());
        assertEquals("1001", response.billerAccountRef());
        assertEquals(new BigDecimal("200.00"), response.originalAmount());
        assertEquals(new BigDecimal("4.00"), response.feeAmount());
        assertEquals(new BigDecimal("204.00"), response.totalAmount());
    }

    @Test
    void fr8_missingRequiredField_throwsIllegalArgumentBeforeCallingAdapter() {
        UUID serviceId = UUID.randomUUID();
        BillerServiceItem service = new BillerServiceItem(
                serviceId, "ELECTROCO", "Electricity Bill", "meterNumber",
                new BigDecimal("5.00"), new BigDecimal("10000.00"), true
        );
        when(catalogService.getActiveService(serviceId)).thenReturn(service);

        assertThrows(IllegalArgumentException.class,
                () -> billInquiryService.inquire(serviceId, Map.of("wrongField", "1001")));
        verifyNoInteractions(electroAdapter);
    }

    @Test
    void fr8_noAdapterRegisteredForBiller_throwsNotFound() {
        UUID serviceId = UUID.randomUUID();
        BillerServiceItem service = new BillerServiceItem(
                serviceId, "AQUACO", "Water Bill", "meterNumber",
                new BigDecimal("5.00"), new BigDecimal("10000.00"), true
        );
        when(catalogService.getActiveService(serviceId)).thenReturn(service);
        when(electroAdapter.billerCode()).thenReturn("ELECTROCO");

        assertThrows(NoSuchElementException.class,
                () -> billInquiryService.inquire(serviceId, Map.of("meterNumber", "2001")));
    }

    @Test
    void fr8_disabledService_rejectsBeforeCallingAdapter() {
        UUID serviceId = UUID.randomUUID();
        when(catalogService.getActiveService(serviceId))
                .thenThrow(new IllegalStateException("SERVICE_DISABLED"));

        assertThrows(IllegalStateException.class,
                () -> billInquiryService.inquire(serviceId, Map.of("meterNumber", "1001")));
        verifyNoInteractions(electroAdapter);
    }
}
