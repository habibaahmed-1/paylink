package com.paylink.paylink.billercatalog.service;

import com.paylink.paylink.billercatalog.domain.Biller;
import com.paylink.paylink.billercatalog.domain.BillerServiceItem;
import com.paylink.paylink.billercatalog.domain.ServiceCategory;
import com.paylink.paylink.billercatalog.repository.BillerRepository;
import com.paylink.paylink.billercatalog.repository.BillerServiceItemRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.UUID;

@Service
public class BillerCatalogService {

    private final BillerRepository billerRepository;
    private final BillerServiceItemRepository serviceRepository;

    public BillerCatalogService(BillerRepository billerRepository,
                                BillerServiceItemRepository serviceRepository) {
        this.billerRepository = billerRepository;
        this.serviceRepository = serviceRepository;
    }

    // --- FR-6: Admin Management ---

    @Transactional
    public Biller createBiller(String code, String name, ServiceCategory category) {
        validateText(code, "Biller code is required");
        validateText(name, "Biller name is required");
        if (category == null) {
            throw new IllegalArgumentException("Service category is required");
        }
        if (billerRepository.existsById(code)) {
            throw new IllegalArgumentException("Biller already exists: " + code);
        }
        return billerRepository.save(new Biller(code, name, category, true));
    }

    @Transactional
    public Biller updateBiller(String code, String name, ServiceCategory category) {
        Biller biller = billerRepository.findById(code)
                .orElseThrow(() -> new NoSuchElementException("Biller not found: " + code));
        validateText(name, "Biller name is required");
        if (category == null) {
            throw new IllegalArgumentException("Service category is required");
        }
        biller.setName(name);
        biller.setCategory(category);
        return billerRepository.save(biller);
    }

    @Transactional
    public Biller disableBiller(String code) {
        Biller biller = billerRepository.findById(code)
                .orElseThrow(() -> new NoSuchElementException("Biller not found: " + code));
        biller.setActive(false);
        List<BillerServiceItem> services = serviceRepository.findByBillerCode(code);
        for (BillerServiceItem service : services) {
            service.setActive(false);
        }
        serviceRepository.saveAll(services);
        return billerRepository.save(biller);
    }

    @Transactional
    public BillerServiceItem createService(UUID serviceId, String billerCode, String name,
                                           String requiredInputField, BigDecimal minAmount,
                                           BigDecimal maxAmount) {
        UUID resolvedId = (serviceId != null) ? serviceId : UUID.randomUUID();
        validateText(name, "Service name is required");
        validateText(requiredInputField, "Required input field is required");
        validateAmounts(minAmount, maxAmount);

        Biller biller = billerRepository.findById(billerCode)
                .orElseThrow(() -> new NoSuchElementException("Biller not found: " + billerCode));
        if (!biller.isActive()) {
            throw new IllegalStateException("Cannot add service to a disabled biller: " + billerCode);
        }
        if (serviceRepository.existsById(resolvedId)) {
            throw new IllegalArgumentException("Service already exists: " + resolvedId);
        }

        BillerServiceItem item = new BillerServiceItem(
                resolvedId, billerCode, name, requiredInputField, minAmount, maxAmount, true
        );
        return serviceRepository.save(item);
    }

    @Transactional
    public BillerServiceItem updateService(UUID serviceId, String name, String requiredInputField,
                                           BigDecimal minAmount, BigDecimal maxAmount) {
        BillerServiceItem item = serviceRepository.findById(serviceId)
                .orElseThrow(() -> new NoSuchElementException("Service not found: " + serviceId));
        validateText(name, "Service name is required");
        validateText(requiredInputField, "Required input field is required");
        validateAmounts(minAmount, maxAmount);

        item.setName(name);
        item.setRequiredInputField(requiredInputField);
        item.setMinAmount(minAmount);
        item.setMaxAmount(maxAmount);
        return serviceRepository.save(item);
    }

    @Transactional
    public BillerServiceItem disableService(UUID serviceId) {
        BillerServiceItem item = serviceRepository.findById(serviceId)
                .orElseThrow(() -> new NoSuchElementException("Service not found: " + serviceId));
        item.setActive(false);
        return serviceRepository.save(item);
    }

    // --- FR-7: Customer/Agent Browsing ---

    @Transactional(readOnly = true)
    public List<Biller> listActiveBillers() {
        return billerRepository.findByActiveTrue();
    }

    @Transactional(readOnly = true)
    public List<BillerServiceItem> listActiveServices(String billerCode) {
        Biller biller = billerRepository.findById(billerCode)
                .orElseThrow(() -> new NoSuchElementException("Biller not found: " + billerCode));
        if (!biller.isActive()) {
            return List.of();
        }
        return serviceRepository.findByBillerCodeAndActiveTrue(billerCode);
    }

    @Transactional(readOnly = true)
    public BillerServiceItem getActiveService(UUID serviceId) {
        if (serviceId == null) {
            throw new IllegalArgumentException("Service ID is required");
        }
        BillerServiceItem service = serviceRepository.findByServiceIdAndActiveTrue(serviceId)
                .orElseThrow(() -> new IllegalStateException("SERVICE_DISABLED or not found: " + serviceId));
        Biller biller = billerRepository.findById(service.getBillerCode())
                .orElseThrow(() -> new IllegalStateException("Biller not found: " + service.getBillerCode()));
        if (!biller.isActive()) {
            throw new IllegalStateException("SERVICE_DISABLED: biller is disabled");
        }
        return service;
    }

    @Transactional
    public Biller updateBillerPromotion(String billerCode, Instant promoStart, Instant promoEnd) {
        validateText(billerCode, "Biller code is required");
        Biller biller = billerRepository.findById(billerCode.trim())
                .orElseThrow(() -> new NoSuchElementException("Biller not found: " + billerCode));
        if (promoStart != null && promoEnd != null && promoEnd.isBefore(promoStart)) {
            throw new IllegalArgumentException("Promo end must be after promo start");
        }
        biller.setPromoWindow(promoStart, promoEnd);
        return billerRepository.save(biller);
    }

    private void validateText(String value, String message) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(message);
        }
    }

    private void validateAmounts(BigDecimal min, BigDecimal max) {
        if (min == null || max == null || min.compareTo(BigDecimal.ZERO) <= 0 || min.compareTo(max) > 0) {
            throw new IllegalArgumentException("Invalid min/max amount range");
        }
    }
}
