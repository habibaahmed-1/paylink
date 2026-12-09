package com.paylink.paylink.billercatalog;

import com.paylink.paylink.billercatalog.domain.Biller;
import com.paylink.paylink.billercatalog.domain.BillerServiceItem;
import com.paylink.paylink.billercatalog.domain.ServiceCategory;
import com.paylink.paylink.billercatalog.repository.BillerRepository;
import com.paylink.paylink.billercatalog.repository.BillerServiceItemRepository;
import com.paylink.paylink.billercatalog.service.BillerCatalogService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BillerCatalogFr6AndFr7Test {

    @Mock
    private BillerRepository billerRepository;

    @Mock
    private BillerServiceItemRepository serviceRepository;

    private BillerCatalogService catalogService;

    @BeforeEach
    void setUp() {
        catalogService = new BillerCatalogService(billerRepository, serviceRepository);
    }

    @Test
    void fr6_ac1_createBillerAndService_succeeds() {
        when(billerRepository.existsById("ELECTROCO")).thenReturn(false);
        when(billerRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        Biller created = catalogService.createBiller("ELECTROCO", "ElectroCo", ServiceCategory.ELECTRICITY);
        assertEquals("ELECTROCO", created.getCode());
        assertTrue(created.isActive());

        UUID serviceId = UUID.randomUUID();
        when(billerRepository.findById("ELECTROCO")).thenReturn(Optional.of(created));
        when(serviceRepository.existsById(serviceId)).thenReturn(false);
        when(serviceRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        BillerServiceItem service = catalogService.createService(
                serviceId, "ELECTROCO", "Electricity Bill", "meterNumber",
                new BigDecimal("5.00"), new BigDecimal("10000.00")
        );
        assertEquals("meterNumber", service.getRequiredInputField());
        assertEquals(serviceId, service.getServiceId());
    }

    @Test
    void fr6_ac3_disableBiller_alsoDisablesItsServices() {
        Biller biller = new Biller("TOPUPNET", "TopUpNet", ServiceCategory.MOBILE_TOPUP, true);
        BillerServiceItem service = new BillerServiceItem(
                UUID.randomUUID(), "TOPUPNET", "Prepaid Recharge", "phoneNumber",
                new BigDecimal("5.00"), new BigDecimal("10000.00"), true
        );
        when(billerRepository.findById("TOPUPNET")).thenReturn(Optional.of(biller));
        when(serviceRepository.findByBillerCode("TOPUPNET")).thenReturn(List.of(service));
        when(billerRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        Biller disabled = catalogService.disableBiller("TOPUPNET");
        assertFalse(disabled.isActive());
        assertFalse(service.isActive());
    }

    @Test
    void fr6_ac4_rejectInvalidOrMissingBiller() {
        assertThrows(IllegalArgumentException.class,
                () -> catalogService.createBiller("", "ElectroCo", ServiceCategory.ELECTRICITY));
        when(billerRepository.findById("MISSING")).thenReturn(Optional.empty());
        assertThrows(NoSuchElementException.class,
                () -> catalogService.disableBiller("MISSING"));
    }

    @Test
    void fr7_ac1_ac2_listActiveBillersAndServicesWithRequiredFields() {
        Biller electro = new Biller("ELECTROCO", "ElectroCo", ServiceCategory.ELECTRICITY, true);
        BillerServiceItem service = new BillerServiceItem(
                UUID.randomUUID(), "ELECTROCO", "Electricity Bill", "meterNumber",
                new BigDecimal("5.00"), new BigDecimal("10000.00"), true
        );
        when(billerRepository.findByActiveTrue()).thenReturn(List.of(electro));
        when(billerRepository.findById("ELECTROCO")).thenReturn(Optional.of(electro));
        when(serviceRepository.findByBillerCodeAndActiveTrue("ELECTROCO")).thenReturn(List.of(service));

        List<Biller> activeBillers = catalogService.listActiveBillers();
        assertEquals(1, activeBillers.size());

        List<BillerServiceItem> activeServices = catalogService.listActiveServices("ELECTROCO");
        assertEquals(1, activeServices.size());
        assertEquals("meterNumber", activeServices.get(0).getRequiredInputField());
    }

    @Test
    void fr7_ac3_ac4_disabledOrEmptyCatalogReturnsEmptyList() {
        Biller disabledBiller = new Biller("AQUACO", "AquaCo", ServiceCategory.WATER, false);
        when(billerRepository.findById("AQUACO")).thenReturn(Optional.of(disabledBiller));
        when(billerRepository.findByActiveTrue()).thenReturn(List.of());

        assertTrue(catalogService.listActiveBillers().isEmpty());
        assertTrue(catalogService.listActiveServices("AQUACO").isEmpty());
    }
}
