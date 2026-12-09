package com.paylink.paylink.billercatalog;

import com.paylink.paylink.billercatalog.domain.ServiceCategory;
import com.paylink.paylink.billercatalog.domain.ServiceFeeConfig;
import com.paylink.paylink.billercatalog.dto.BillInquiryResponse;
import com.paylink.paylink.billercatalog.service.BillInquiryService;
import com.paylink.paylink.billercatalog.service.BillerCatalogService;
import com.paylink.paylink.billercatalog.service.FeeService;
import com.paylink.paylink.integration.ports.BillerAdapter;
import com.paylink.paylink.integration.ports.BillerBill;
import com.paylink.paylink.integration.ports.BillerInquiry;
import com.paylink.paylink.integration.ports.BillerOutcome;
import com.paylink.paylink.integration.ports.BillerPayment;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
@Transactional
class HardCase8AddNewBillerTest {

    @Autowired
    private BillerCatalogService catalogService;

    @Autowired
    private FeeService feeService;

    @Test
    void hardCase8_addingNewBillerViaConfigAndAdapter_worksWithoutModifyingExistingModules() {
        UUID newServiceId = UUID.randomUUID();
        catalogService.createBiller("FIBER_NET", "FiberNet Home Internet", ServiceCategory.INTERNET);
        catalogService.createService(
                newServiceId,
                "FIBER_NET",
                "Fiber Monthly Subscription",
                "landlineNumber",
                new BigDecimal("50.00"),
                new BigDecimal("3000.00")
        );
        feeService.saveOrUpdateConfig(
                ServiceFeeConfig.fixed(newServiceId, new BigDecimal("4.50"), new BigDecimal("0.10"))
        );

        BillerAdapter fiberNetAdapter = new BillerAdapter() {
            @Override
            public String billerCode() {
                return "FIBER_NET";
            }

            @Override
            public BillerBill inquire(BillerInquiry inquiry) {
                return new BillerBill("02-33445566", new BigDecimal("250.00"));
            }

            @Override
            public BillerOutcome submitPayment(BillerPayment request) {
                return null;
            }

            @Override
            public BillerOutcome queryStatus(String paymentReference) {
                return null;
            }
        };

        BillInquiryService inquiryServiceWithNewBiller = new BillInquiryService(
                catalogService,
                List.of(fiberNetAdapter),
                feeService
        );

        assertTrue(catalogService.listActiveBillers().stream().anyMatch(b -> "FIBER_NET".equals(b.getCode())));

        BillInquiryResponse response = inquiryServiceWithNewBiller.inquire(
                newServiceId,
                Map.of("landlineNumber", "02-33445566")
        );

        assertEquals("FIBER_NET", response.billerCode());
        assertEquals(new BigDecimal("250.00"), response.originalAmount());
        assertEquals(new BigDecimal("4.50"), response.feeAmount());
        assertEquals(new BigDecimal("254.50"), response.totalAmount());
    }
}
