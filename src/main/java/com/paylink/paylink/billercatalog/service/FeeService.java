package com.paylink.paylink.billercatalog.service;

import com.paylink.paylink.billercatalog.domain.Biller;
import com.paylink.paylink.billercatalog.domain.BillerServiceItem;
import com.paylink.paylink.billercatalog.domain.ServiceFeeConfig;
import com.paylink.paylink.billercatalog.dto.FeeQuote;
import com.paylink.paylink.billercatalog.fee.FeeCalculationStrategy;
import com.paylink.paylink.billercatalog.fee.FixedFeeStrategy;
import com.paylink.paylink.billercatalog.fee.PercentageFeeStrategy;
import com.paylink.paylink.billercatalog.fee.PromotionalFeeDecorator;
import com.paylink.paylink.billercatalog.fee.TieredFeeStrategy;
import com.paylink.paylink.billercatalog.repository.BillerRepository;
import com.paylink.paylink.billercatalog.repository.BillerServiceItemRepository;
import com.paylink.paylink.billercatalog.repository.ServiceFeeConfigRepository;
import com.paylink.paylink.shared.contracts.FeePort;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.NoSuchElementException;
import java.util.UUID;

@Service
public class FeeService implements FeePort {

    private static final BigDecimal DEFAULT_FIXED_FEE = new BigDecimal("5.00");

    private final ServiceFeeConfigRepository configRepository;
    private final BillerServiceItemRepository serviceRepository;
    private final BillerRepository billerRepository;

    @Autowired
    public FeeService(ServiceFeeConfigRepository configRepository,
                      BillerServiceItemRepository serviceRepository,
                      BillerRepository billerRepository) {
        this.configRepository = configRepository;
        this.serviceRepository = serviceRepository;
        this.billerRepository = billerRepository;
    }

    public FeeService(ServiceFeeConfigRepository configRepository,
                      BillerServiceItemRepository serviceRepository) {
        this(configRepository, serviceRepository, null);
    }

    // --- Shared Contract: FeePort ---

    @Override
    @Transactional(readOnly = true)
    public BigDecimal calculateFee(UUID serviceId, BigDecimal billAmount) {
        return calculateQuote(serviceId, billAmount, false).feeAmount();
    }

    @Override
    @Transactional(readOnly = true)
    public BigDecimal calculateCommission(UUID serviceId, BigDecimal feeAmount) {
        if (feeAmount == null || feeAmount.signum() <= 0 || serviceId == null) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }
        ServiceFeeConfig config = configRepository.findById(serviceId).orElse(null);
        if (config == null || config.getAgentCommissionRate() == null) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }
        return feeAmount.multiply(config.getAgentCommissionRate()).setScale(2, RoundingMode.HALF_UP);
    }

    // --- FR-24: Dynamic Fee & Promo Configuration ---

    @Transactional
    public ServiceFeeConfig saveOrUpdateConfig(ServiceFeeConfig config) {
        if (config == null || config.getServiceId() == null) {
            throw new IllegalArgumentException("Service ID is required for fee configuration");
        }
        if (!serviceRepository.existsById(config.getServiceId())) {
            throw new NoSuchElementException("Service not found: " + config.getServiceId());
        }
        if (config.getStrategyType() == null) {
            throw new IllegalArgumentException("strategyType is required");
        }
        requireNonNegative(config.getAgentCommissionRate(), "agentCommissionRate");
        if (config.getAgentCommissionRate().compareTo(BigDecimal.ONE) > 0) {
            throw new IllegalArgumentException("Agent commission rate must be between 0 and 1");
        }
        switch (config.getStrategyType()) {
            case FIXED -> requireNonNegative(config.getFixedAmount(), "fixedAmount");
            case PERCENTAGE -> {
                requireNonNegative(config.getPercentageRate(), "percentageRate");
                requireNonNegative(config.getMinimumFee(), "minimumFee");
            }
            case TIERED -> {
                requireNonNegative(config.getTierThreshold(), "tierThreshold");
                requireNonNegative(config.getLowerTierFee(), "lowerTierFee");
                requireNonNegative(config.getUpperTierFee(), "upperTierFee");
            }
        }
        if (config.getPromoStart() != null && config.getPromoEnd() != null
                && config.getPromoEnd().isBefore(config.getPromoStart())) {
            throw new IllegalArgumentException("Promo end must be after promo start");
        }
        return configRepository.save(config);
    }

    @Transactional
    public ServiceFeeConfig updatePromotion(UUID serviceId, Instant promoStart, Instant promoEnd) {
        ServiceFeeConfig config = configRepository.findById(serviceId)
                .orElseThrow(() -> new NoSuchElementException("Fee config not found for service: " + serviceId));
        if (promoStart != null && promoEnd != null && promoEnd.isBefore(promoStart)) {
            throw new IllegalArgumentException("Promo end must be after promo start");
        }
        config.setPromoWindow(promoStart, promoEnd);
        return configRepository.save(config);
    }

    // --- FR-16 & FR-17: Fee & Agent Commission Calculation ---

    @Transactional(readOnly = true)
    public FeeQuote calculateQuote(UUID serviceId, BigDecimal billAmount, boolean agentInitiated) {
        if (billAmount == null || billAmount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("Bill amount must be positive");
        }

        BigDecimal normalizedAmount = billAmount.setScale(2, RoundingMode.HALF_UP);
        ServiceFeeConfig config = (serviceId != null)
                ? configRepository.findById(serviceId).orElse(null)
                : null;
        Biller biller = findBillerForService(serviceId);

        FeeCalculationStrategy strategy = buildStrategy(config, biller);
        BigDecimal feeAmount = strategy.calculateFee(normalizedAmount).setScale(2, RoundingMode.HALF_UP);
        BigDecimal totalAmount = normalizedAmount.add(feeAmount).setScale(2, RoundingMode.HALF_UP);

        BigDecimal commission = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        if (agentInitiated && config != null && config.getAgentCommissionRate() != null) {
            commission = feeAmount.multiply(config.getAgentCommissionRate())
                    .setScale(2, RoundingMode.HALF_UP);
        }

        boolean promotionalApplied = isBillerPromoActive(biller) || isServicePromoActive(config);

        return new FeeQuote(
                normalizedAmount,
                feeAmount,
                totalAmount,
                commission,
                promotionalApplied
        );
    }

    public FeeCalculationStrategy buildStrategy(ServiceFeeConfig config) {
        return buildStrategy(config, null);
    }

    public FeeCalculationStrategy buildStrategy(ServiceFeeConfig config, Biller biller) {
        FeeCalculationStrategy base;
        if (config == null) {
            base = new FixedFeeStrategy(DEFAULT_FIXED_FEE);
        } else {
            base = switch (config.getStrategyType()) {
                case FIXED -> new FixedFeeStrategy(
                        config.getFixedAmount() != null ? config.getFixedAmount() : DEFAULT_FIXED_FEE
                );
                case PERCENTAGE -> new PercentageFeeStrategy(
                        config.getPercentageRate() != null ? config.getPercentageRate() : BigDecimal.ZERO,
                        config.getMinimumFee() != null ? config.getMinimumFee() : BigDecimal.ZERO
                );
                case TIERED -> new TieredFeeStrategy(
                        config.getTierThreshold() != null ? config.getTierThreshold() : BigDecimal.ZERO,
                        config.getLowerTierFee() != null ? config.getLowerTierFee() : BigDecimal.ZERO,
                        config.getUpperTierFee() != null ? config.getUpperTierFee() : BigDecimal.ZERO
                );
            };
        }

        if (biller != null && biller.getPromoStart() != null && biller.getPromoEnd() != null) {
            base = new PromotionalFeeDecorator(base, biller.getPromoStart(), biller.getPromoEnd());
        }
        if (config != null && config.getPromoStart() != null && config.getPromoEnd() != null) {
            base = new PromotionalFeeDecorator(base, config.getPromoStart(), config.getPromoEnd());
        }
        return base;
    }

    private Biller findBillerForService(UUID serviceId) {
        if (serviceId == null || serviceRepository == null || billerRepository == null) {
            return null;
        }
        return serviceRepository.findById(serviceId)
                .map(BillerServiceItem::getBillerCode)
                .flatMap(billerRepository::findById)
                .orElse(null);
    }

    private boolean isBillerPromoActive(Biller biller) {
        if (biller == null || biller.getPromoStart() == null || biller.getPromoEnd() == null) {
            return false;
        }
        Instant now = Instant.now();
        return !now.isBefore(biller.getPromoStart()) && !now.isAfter(biller.getPromoEnd());
    }

    private boolean isServicePromoActive(ServiceFeeConfig config) {
        if (config == null || config.getPromoStart() == null || config.getPromoEnd() == null) {
            return false;
        }
        Instant now = Instant.now();
        return !now.isBefore(config.getPromoStart()) && !now.isAfter(config.getPromoEnd());
    }

    private void requireNonNegative(BigDecimal value, String field) {
        if (value == null || value.signum() < 0) {
            throw new IllegalArgumentException(field + " is required and cannot be negative");
        }
    }
}
