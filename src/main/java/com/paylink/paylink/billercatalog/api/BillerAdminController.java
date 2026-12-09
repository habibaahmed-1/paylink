package com.paylink.paylink.billercatalog.api;

import com.paylink.paylink.billercatalog.domain.*;
import com.paylink.paylink.billercatalog.dto.*;
import com.paylink.paylink.billercatalog.service.*;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/admin/billers")
public class BillerAdminController {

    private static final String USER = "X-Admin-User";

    private final BillerCatalogService catalogService;
    private final FeeService feeService;
    private final ReportingService reportingService;
    private final SystemLimitService limitService;
    private final CatalogAuditService auditService;

    public BillerAdminController(BillerCatalogService catalogService,
                                 FeeService feeService,
                                 ReportingService reportingService,
                                 SystemLimitService limitService,
                                 CatalogAuditService auditService) {
        this.catalogService = catalogService;
        this.feeService = feeService;
        this.reportingService = reportingService;
        this.limitService = limitService;
        this.auditService = auditService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Biller createBiller(@RequestHeader(value = USER, defaultValue = "ADMIN") String actor,
                               @RequestBody CreateBillerRequest request) {
        Biller result = catalogService.createBiller(request.billerCode(), request.name(), request.category());
        auditService.record(actor, "CREATE_BILLER", result.getCode(), "Created biller");
        return result;
    }

    @PutMapping("/{billerCode}")
    public Biller updateBiller(@RequestHeader(value = USER, defaultValue = "ADMIN") String actor,
                               @PathVariable String billerCode,
                               @RequestBody CreateBillerRequest request) {
        Biller result = catalogService.updateBiller(billerCode, request.name(), request.category());
        auditService.record(actor, "UPDATE_BILLER", billerCode, "Updated biller");
        return result;
    }

    @PatchMapping("/{billerCode}/disable")
    public Biller disableBiller(@RequestHeader(value = USER, defaultValue = "ADMIN") String actor,
                                @PathVariable String billerCode) {
        Biller result = catalogService.disableBiller(billerCode);
        auditService.record(actor, "DISABLE_BILLER", billerCode, "Disabled biller");
        return result;
    }

    @PatchMapping("/{billerCode}/promotion")
    public Biller updateBillerPromotion(@RequestHeader(value = USER, defaultValue = "ADMIN") String actor,
                                        @PathVariable String billerCode,
                                        @RequestParam(required = false) Instant promoStart,
                                        @RequestParam(required = false) Instant promoEnd) {
        Biller result = catalogService.updateBillerPromotion(billerCode, promoStart, promoEnd);
        auditService.record(actor, "UPDATE_PROMOTION", billerCode, "Promotion changed");
        return result;
    }

    @PostMapping("/services")
    @ResponseStatus(HttpStatus.CREATED)
    public BillerServiceItem createService(@RequestHeader(value = USER, defaultValue = "ADMIN") String actor,
                                           @RequestBody CreateServiceRequest request) {
        BillerServiceItem result = catalogService.createService(
                request.serviceId(), request.billerCode(), request.name(),
                request.requiredInputField(), request.minAmount(), request.maxAmount());
        auditService.record(actor, "CREATE_SERVICE", result.getServiceId().toString(), "Created service");
        return result;
    }

    @PutMapping("/services/{serviceId}")
    public BillerServiceItem updateService(@RequestHeader(value = USER, defaultValue = "ADMIN") String actor,
                                           @PathVariable UUID serviceId,
                                           @RequestBody CreateServiceRequest request) {
        BillerServiceItem result = catalogService.updateService(
                serviceId, request.name(), request.requiredInputField(),
                request.minAmount(), request.maxAmount());
        auditService.record(actor, "UPDATE_SERVICE", serviceId.toString(), "Updated service");
        return result;
    }

    @PatchMapping("/services/{serviceId}/disable")
    public BillerServiceItem disableService(@RequestHeader(value = USER, defaultValue = "ADMIN") String actor,
                                            @PathVariable UUID serviceId) {
        BillerServiceItem result = catalogService.disableService(serviceId);
        auditService.record(actor, "DISABLE_SERVICE", serviceId.toString(), "Disabled service");
        return result;
    }

    @PutMapping("/services/{serviceId}/fee-config")
    public ServiceFeeConfig configureFee(@RequestHeader(value = USER, defaultValue = "ADMIN") String actor,
                                         @PathVariable UUID serviceId,
                                         @RequestBody FeeConfigRequest request) {
        ServiceFeeConfig config = new ServiceFeeConfig(serviceId, request.strategyType());
        config.setFixedAmount(request.fixedAmount());
        config.setPercentageRate(request.percentageRate());
        config.setMinimumFee(request.minimumFee());
        config.setTierThreshold(request.tierThreshold());
        config.setLowerTierFee(request.lowerTierFee());
        config.setUpperTierFee(request.upperTierFee());
        config.setAgentCommissionRate(request.agentCommissionRate());
        config.setPromoWindow(request.promoStart(), request.promoEnd());
        ServiceFeeConfig result = feeService.saveOrUpdateConfig(config);
        auditService.record(actor, "UPDATE_FEE_CONFIG", serviceId.toString(), "Fee config changed");
        return result;
    }

    @PatchMapping("/services/{serviceId}/promotion")
    public ServiceFeeConfig updatePromotion(@RequestHeader(value = USER, defaultValue = "ADMIN") String actor,
                                            @PathVariable UUID serviceId,
                                            @RequestParam(required = false) Instant promoStart,
                                            @RequestParam(required = false) Instant promoEnd) {
        ServiceFeeConfig result = feeService.updatePromotion(serviceId, promoStart, promoEnd);
        auditService.record(actor, "UPDATE_SERVICE_PROMO", serviceId.toString(), "Service promotion changed");
        return result;
    }

    @GetMapping("/limits")
    public SystemLimitConfig getLimits() {
        return limitService.getCurrentLimits();
    }

    @PutMapping("/limits")
    public SystemLimitConfig updateLimits(@RequestHeader(value = USER, defaultValue = "ADMIN") String actor,
                                          @RequestBody SystemLimitConfig request) {
        SystemLimitConfig result = limitService.updateLimits(request);
        auditService.record(actor, "UPDATE_LIMITS", "DEFAULT", "Limits changed");
        return result;
    }

    @GetMapping("/reports/daily")
    public DailyReportResponse getDailyReport(
            @RequestHeader(value = USER, defaultValue = "ADMIN") String actor,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        LocalDate target = (date != null) ? date : LocalDate.now();
        DailyReportResponse report = reportingService.generateDailyReport(target);
        auditService.record(actor, "VIEW_DAILY_REPORT", target.toString(), "Viewed daily report");
        return report;
    }

    @GetMapping("/audit-logs")
    public List<CatalogAuditLog> getAuditLogs() {
        return auditService.listAll();
    }
}
