package com.paylink.paylink.billercatalog.api;

import com.paylink.paylink.billercatalog.domain.Biller;
import com.paylink.paylink.billercatalog.domain.BillerServiceItem;
import com.paylink.paylink.billercatalog.domain.ServiceFeeConfig;
import com.paylink.paylink.billercatalog.dto.CreateBillerRequest;
import com.paylink.paylink.billercatalog.dto.CreateServiceRequest;
import com.paylink.paylink.billercatalog.dto.DailyReportResponse;
import com.paylink.paylink.billercatalog.dto.FeeConfigRequest;
import com.paylink.paylink.billercatalog.service.BillerCatalogService;
import com.paylink.paylink.billercatalog.service.FeeService;
import com.paylink.paylink.billercatalog.service.ReportingService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@RestController
@RequestMapping("/api/admin/billers")
public class BillerAdminController {

    private final BillerCatalogService catalogService;
    private final FeeService feeService;
    private final ReportingService reportingService;

    public BillerAdminController(BillerCatalogService catalogService,
                                 FeeService feeService,
                                 ReportingService reportingService) {
        this.catalogService = catalogService;
        this.feeService = feeService;
        this.reportingService = reportingService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Biller createBiller(@RequestBody CreateBillerRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("Biller request body is required");
        }
        return catalogService.createBiller(request.billerCode(), request.name(), request.category());
    }

    @PutMapping("/{billerCode}")
    public Biller updateBiller(@PathVariable String billerCode, @RequestBody CreateBillerRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("Biller request body is required");
        }
        return catalogService.updateBiller(billerCode, request.name(), request.category());
    }

    @PatchMapping("/{billerCode}/disable")
    public Biller disableBiller(@PathVariable String billerCode) {
        return catalogService.disableBiller(billerCode);
    }

    @PostMapping("/services")
    @ResponseStatus(HttpStatus.CREATED)
    public BillerServiceItem createService(@RequestBody CreateServiceRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("Service request body is required");
        }
        return catalogService.createService(
                request.serviceId(),
                request.billerCode(),
                request.name(),
                request.requiredInputField(),
                request.minAmount(),
                request.maxAmount()
        );
    }

    @PutMapping("/services/{serviceId}")
    public BillerServiceItem updateService(@PathVariable UUID serviceId, @RequestBody CreateServiceRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("Service request body is required");
        }
        return catalogService.updateService(
                serviceId,
                request.name(),
                request.requiredInputField(),
                request.minAmount(),
                request.maxAmount()
        );
    }

    @PatchMapping("/services/{serviceId}/disable")
    public BillerServiceItem disableService(@PathVariable UUID serviceId) {
        return catalogService.disableService(serviceId);
    }

    @PutMapping("/services/{serviceId}/fee-config")
    public ServiceFeeConfig configureFee(@PathVariable UUID serviceId, @RequestBody FeeConfigRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("Fee config request body is required");
        }
        ServiceFeeConfig config = new ServiceFeeConfig(serviceId, request.strategyType());
        config.setFixedAmount(request.fixedAmount());
        config.setPercentageRate(request.percentageRate());
        config.setMinimumFee(request.minimumFee());
        config.setTierThreshold(request.tierThreshold());
        config.setLowerTierFee(request.lowerTierFee());
        config.setUpperTierFee(request.upperTierFee());
        config.setAgentCommissionRate(request.agentCommissionRate());
        config.setPromoWindow(request.promoStart(), request.promoEnd());
        return feeService.saveOrUpdateConfig(config);
    }

    @PatchMapping("/services/{serviceId}/promotion")
    public ServiceFeeConfig updatePromotion(@PathVariable UUID serviceId,
                                            @RequestParam(required = false) Instant promoStart,
                                            @RequestParam(required = false) Instant promoEnd) {
        return feeService.updatePromotion(serviceId, promoStart, promoEnd);
    }

    @GetMapping("/reports/daily")
    public DailyReportResponse getDailyReport(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        LocalDate targetDate = (date != null) ? date : LocalDate.now();
        return reportingService.generateDailyReport(targetDate);
    }
}
