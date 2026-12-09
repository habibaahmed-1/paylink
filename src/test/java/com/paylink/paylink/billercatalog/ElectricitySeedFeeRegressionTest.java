package com.paylink.paylink.billercatalog;

import com.paylink.paylink.billercatalog.domain.FeeStrategyType;
import com.paylink.paylink.billercatalog.domain.ServiceFeeConfig;
import com.paylink.paylink.billercatalog.dto.FeeQuote;
import com.paylink.paylink.billercatalog.service.BillerCatalogService;
import com.paylink.paylink.billercatalog.service.FeeService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Transactional
class ElectricitySeedFeeRegressionTest {

    private static final UUID ELECTRO_SERVICE_ID =
            UUID.fromString("11111111-1111-1111-1111-111111111101");

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void loadRealMigrations() {
        FlywayMigrationTestHelper.applyRealMigrations(jdbcTemplate);
    }

    @Autowired
    private FeeService feeService;

    @Autowired
    private BillerCatalogService catalogService;

    @Test
    void electricityBill350ShouldChargeFixed250FeeOnSeededData() {
        FeeQuote quote = feeService.calculateQuote(
                ELECTRO_SERVICE_ID,
                new BigDecimal("350.00"),
                true
        );

        assertEquals(new BigDecimal("350.00"), quote.originalAmount());
        assertEquals(new BigDecimal("2.50"), quote.feeAmount());
        assertEquals(new BigDecimal("352.50"), quote.totalAmount());
        assertEquals(new BigDecimal("1.00"), quote.agentCommission());
    }

    @Test
    void missingOrNegativeFeeFieldsShouldBeRejected() {
        ServiceFeeConfig negativeFee = ServiceFeeConfig.fixed(
                ELECTRO_SERVICE_ID,
                new BigDecimal("-1.00"),
                new BigDecimal("0.40")
        );
        assertThrows(IllegalArgumentException.class, () -> feeService.saveOrUpdateConfig(negativeFee));

        ServiceFeeConfig missingCommission = new ServiceFeeConfig(ELECTRO_SERVICE_ID, FeeStrategyType.FIXED);
        missingCommission.setFixedAmount(new BigDecimal("2.50"));
        missingCommission.setAgentCommissionRate(null);
        assertThrows(IllegalArgumentException.class, () -> feeService.saveOrUpdateConfig(missingCommission));
    }

    @Test
    void disabledServiceShouldThrowIllegalStateException() {
        catalogService.disableService(ELECTRO_SERVICE_ID);
        assertThrows(IllegalStateException.class,
                () -> catalogService.getActiveService(ELECTRO_SERVICE_ID));
    }

    @Test
    void v204SetsElectricityMinAmountTo5() {
        assertEquals(new BigDecimal("5.00"),
                catalogService.getActiveService(ELECTRO_SERVICE_ID).getMinAmount());
    }
}
