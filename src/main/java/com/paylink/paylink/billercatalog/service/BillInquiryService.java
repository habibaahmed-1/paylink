package com.paylink.paylink.billercatalog.service;

import com.paylink.paylink.billercatalog.domain.BillerServiceItem;
import com.paylink.paylink.billercatalog.dto.BillInquiryResponse;
import com.paylink.paylink.billercatalog.dto.FeeQuote;
import com.paylink.paylink.billercatalog.fee.FeeCalculationStrategy;
import com.paylink.paylink.billercatalog.fee.FixedFeeStrategy;
import com.paylink.paylink.integration.ports.BillerAdapter;
import com.paylink.paylink.integration.ports.BillerBill;
import com.paylink.paylink.integration.ports.BillerInquiry;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.UUID;

@Service
public class BillInquiryService {

    private final BillerCatalogService catalogService;
    private final List<BillerAdapter> billerAdapters;
    private final FeeService feeService;
    private final FeeCalculationStrategy fallbackStrategy;

    @Autowired
    public BillInquiryService(BillerCatalogService catalogService,
                              List<BillerAdapter> billerAdapters,
                              FeeService feeService) {
        this.catalogService = catalogService;
        this.billerAdapters = billerAdapters != null ? billerAdapters : List.of();
        this.feeService = feeService;
        this.fallbackStrategy = new FixedFeeStrategy(new BigDecimal("5.00"));
    }

    public BillInquiryService(BillerCatalogService catalogService,
                              List<BillerAdapter> billerAdapters) {
        this.catalogService = catalogService;
        this.billerAdapters = billerAdapters != null ? billerAdapters : List.of();
        this.feeService = null;
        this.fallbackStrategy = new FixedFeeStrategy(new BigDecimal("5.00"));
    }

    public BillInquiryResponse inquire(UUID serviceId, Map<String, String> fields) {
        BillerBill bill = fetchAndValidateBill(serviceId, fields);
        BillerServiceItem service = catalogService.getActiveService(serviceId);
        BigDecimal dueAmount = bill.billAmount().setScale(2, RoundingMode.HALF_UP);

        if (feeService != null) {
            FeeQuote quote = feeService.calculateQuote(serviceId, dueAmount, false);
            return new BillInquiryResponse(
                    service.getBillerCode(),
                    service.getServiceId(),
                    service.getName(),
                    bill.billerAccountRef(),
                    quote.originalAmount(),
                    quote.feeAmount(),
                    quote.totalAmount(),
                    quote.promotionalApplied()
            );
        }
        return inquire(serviceId, fields, fallbackStrategy);
    }

    public BillInquiryResponse inquire(UUID serviceId, Map<String, String> fields, FeeCalculationStrategy strategy) {
        BillerBill bill = fetchAndValidateBill(serviceId, fields);
        BillerServiceItem service = catalogService.getActiveService(serviceId);
        BigDecimal dueAmount = bill.billAmount().setScale(2, RoundingMode.HALF_UP);

        BigDecimal feeAmount = strategy.calculateFee(dueAmount).setScale(2, RoundingMode.HALF_UP);
        BigDecimal totalAmount = dueAmount.add(feeAmount).setScale(2, RoundingMode.HALF_UP);
        boolean promotionalApplied = feeAmount.compareTo(BigDecimal.ZERO) == 0;

        return new BillInquiryResponse(
                service.getBillerCode(),
                service.getServiceId(),
                service.getName(),
                bill.billerAccountRef(),
                dueAmount,
                feeAmount,
                totalAmount,
                promotionalApplied
        );
    }

    private BillerBill fetchAndValidateBill(UUID serviceId, Map<String, String> fields) {
        if (serviceId == null) {
            throw new IllegalArgumentException("Service ID is required");
        }
        if (fields == null || fields.isEmpty()) {
            throw new IllegalArgumentException("Inquiry fields are required");
        }

        BillerServiceItem service = catalogService.getActiveService(serviceId);

        String requiredField = service.getRequiredInputField();
        String fieldValue = fields.get(requiredField);
        if (fieldValue == null || fieldValue.isBlank()) {
            throw new IllegalArgumentException("Missing required field: " + requiredField);
        }

        BillerAdapter adapter = billerAdapters.stream()
                .filter(a -> service.getBillerCode().equalsIgnoreCase(a.billerCode()))
                .findFirst()
                .orElseThrow(() -> new NoSuchElementException("No biller adapter registered for: " + service.getBillerCode()));

        BillerBill bill = adapter.inquire(new BillerInquiry(serviceId, fields));
        if (bill == null || bill.billAmount() == null) {
            throw new NoSuchElementException("No bill returned from biller: " + service.getBillerCode());
        }

        BigDecimal dueAmount = bill.billAmount().setScale(2, RoundingMode.HALF_UP);
        if (dueAmount.compareTo(service.getMinAmount()) < 0 || dueAmount.compareTo(service.getMaxAmount()) > 0) {
            throw new IllegalArgumentException("Bill amount is outside allowed service limits");
        }
        return bill;
    }
}
