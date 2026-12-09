package com.paylink.paylink.billercatalog;

import com.paylink.paylink.billercatalog.domain.ServiceFeeConfig;
import com.paylink.paylink.billercatalog.dto.FeeQuote;
import com.paylink.paylink.billercatalog.repository.BillerServiceItemRepository;
import com.paylink.paylink.billercatalog.repository.ServiceFeeConfigRepository;
import com.paylink.paylink.billercatalog.service.FeeService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FeeAndConfigFr17AndFr24Test {

    @Mock
    private ServiceFeeConfigRepository configRepository;

    @Mock
    private BillerServiceItemRepository serviceRepository;

    private FeeService feeService;

    @BeforeEach
    void setUp() {
        feeService = new FeeService(configRepository, serviceRepository);
    }

    @Test
    void fr17_agentInitiatedPayment_calculatesCommissionFromFee() {
        UUID serviceId = UUID.randomUUID();
        // 2% fee (min 1.00), 15% agent commission on the fee
        ServiceFeeConfig config = ServiceFeeConfig.percentage(
                serviceId, new BigDecimal("0.02"), new BigDecimal("1.00"), new BigDecimal("0.15")
        );
        when(configRepository.findById(serviceId)).thenReturn(Optional.of(config));

        FeeQuote agentQuote = feeService.calculateQuote(serviceId, new BigDecimal("500.00"), true);
        assertEquals(new BigDecimal("10.00"), agentQuote.feeAmount());
        assertEquals(new BigDecimal("1.50"), agentQuote.agentCommission());
        assertEquals(new BigDecimal("510.00"), agentQuote.totalAmount());

        FeeQuote customerQuote = feeService.calculateQuote(serviceId, new BigDecimal("500.00"), false);
        assertEquals(new BigDecimal("0.00"), customerQuote.agentCommission());
    }

    @Test
    void fr24_dynamicPromoWindow_waivesFeesDuringActivePromo() {
        UUID serviceId = UUID.randomUUID();
        ServiceFeeConfig config = ServiceFeeConfig.fixed(
                serviceId, new BigDecimal("5.00"), new BigDecimal("0.20")
        );
        config.setPromoWindow(
                Instant.now().minus(1, ChronoUnit.HOURS),
                Instant.now().plus(1, ChronoUnit.HOURS)
        );
        when(configRepository.findById(serviceId)).thenReturn(Optional.of(config));

        FeeQuote quote = feeService.calculateQuote(serviceId, new BigDecimal("100.00"), true);
        assertTrue(quote.promotionalApplied());
        assertEquals(new BigDecimal("0.00"), quote.feeAmount());
        assertEquals(new BigDecimal("0.00"), quote.agentCommission());
        assertEquals(new BigDecimal("100.00"), quote.totalAmount());
    }

    @Test
    void fr24_updatingConfig_immediatelyChangesCalculatedFee() {
        UUID serviceId = UUID.randomUUID();
        when(serviceRepository.existsById(serviceId)).thenReturn(true);
        when(configRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        ServiceFeeConfig initial = ServiceFeeConfig.fixed(serviceId, new BigDecimal("3.00"), BigDecimal.ZERO);
        feeService.saveOrUpdateConfig(initial);
        when(configRepository.findById(serviceId)).thenReturn(Optional.of(initial));
        assertEquals(new BigDecimal("3.00"), feeService.calculateQuote(serviceId, new BigDecimal("100.00"), false).feeAmount());

        ServiceFeeConfig updated = ServiceFeeConfig.tiered(
                serviceId, new BigDecimal("200.00"), new BigDecimal("2.00"), new BigDecimal("8.00"), BigDecimal.ZERO
        );
        feeService.saveOrUpdateConfig(updated);
        when(configRepository.findById(serviceId)).thenReturn(Optional.of(updated));

        FeeQuote afterUpdate = feeService.calculateQuote(serviceId, new BigDecimal("250.00"), false);
        assertFalse(afterUpdate.promotionalApplied());
        assertEquals(new BigDecimal("8.00"), afterUpdate.feeAmount());
    }

    @Test
    void fr24_invalidCommissionRate_isRejected() {
        UUID serviceId = UUID.randomUUID();
        when(serviceRepository.existsById(serviceId)).thenReturn(true);

        ServiceFeeConfig invalid = ServiceFeeConfig.fixed(serviceId, new BigDecimal("5.00"), new BigDecimal("1.50"));
        assertThrows(IllegalArgumentException.class, () -> feeService.saveOrUpdateConfig(invalid));
    }
}
