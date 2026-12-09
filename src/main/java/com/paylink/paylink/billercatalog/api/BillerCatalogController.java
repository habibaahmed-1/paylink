package com.paylink.paylink.billercatalog.api;

import com.paylink.paylink.billercatalog.domain.Biller;
import com.paylink.paylink.billercatalog.domain.BillerServiceItem;
import com.paylink.paylink.billercatalog.domain.ServiceCategory;
import com.paylink.paylink.billercatalog.dto.BillInquiryRequest;
import com.paylink.paylink.billercatalog.dto.BillInquiryResponse;
import com.paylink.paylink.billercatalog.dto.FeeQuote;
import com.paylink.paylink.billercatalog.service.BillInquiryService;
import com.paylink.paylink.billercatalog.service.BillerCatalogService;
import com.paylink.paylink.billercatalog.service.FeeService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/billers")
public class BillerCatalogController {

    private final BillerCatalogService catalogService;
    private final BillInquiryService inquiryService;
    private final FeeService feeService;

    public BillerCatalogController(BillerCatalogService catalogService,
                                   BillInquiryService inquiryService,
                                   FeeService feeService) {
        this.catalogService = catalogService;
        this.inquiryService = inquiryService;
        this.feeService = feeService;
    }

    @GetMapping
    public List<Biller> listBillers(@RequestParam(required = false) ServiceCategory category) {
        List<Biller> active = catalogService.listActiveBillers();
        if (category != null) {
            return active.stream().filter(b -> b.getCategory() == category).toList();
        }
        return active;
    }

    @GetMapping("/{billerCode}/services")
    public List<BillerServiceItem> listBillerServices(@PathVariable String billerCode) {
        return catalogService.listActiveServices(billerCode);
    }

    @GetMapping("/services/{serviceId}")
    public BillerServiceItem getService(@PathVariable UUID serviceId) {
        return catalogService.getActiveService(serviceId);
    }

    @PostMapping("/inquire")
    public BillInquiryResponse inquireBill(@RequestBody BillInquiryRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("Inquiry request body is required");
        }
        return inquiryService.inquire(request.serviceId(), request.fields());
    }

    @GetMapping("/services/{serviceId}/fee-quote")
    public FeeQuote quoteFee(@PathVariable UUID serviceId,
                             @RequestParam BigDecimal amount,
                             @RequestParam(defaultValue = "false") boolean agent) {
        return feeService.calculateQuote(serviceId, amount, agent);
    }
}
