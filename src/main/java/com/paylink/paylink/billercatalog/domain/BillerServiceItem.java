package com.paylink.paylink.billercatalog.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.util.UUID;

@Entity
@Table(name = "biller_services")
public class BillerServiceItem {

    @Id
    @Column(name = "service_id")
    private UUID serviceId;

    @Column(name = "biller_code", nullable = false, length = 50)
    private String billerCode;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(name = "required_input_field", nullable = false, length = 50)
    private String requiredInputField;

    @Column(name = "min_amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal minAmount;

    @Column(name = "max_amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal maxAmount;

    @Column(nullable = false)
    private boolean active = true;

    protected BillerServiceItem() {
    }

    public BillerServiceItem(UUID serviceId, String billerCode, String name,
                             String requiredInputField, BigDecimal minAmount,
                             BigDecimal maxAmount, boolean active) {
        this.serviceId = serviceId;
        this.billerCode = billerCode;
        this.name = name;
        this.requiredInputField = requiredInputField;
        this.minAmount = minAmount;
        this.maxAmount = maxAmount;
        this.active = active;
    }

    public UUID getServiceId() { return serviceId; }
    public String getBillerCode() { return billerCode; }
    public String getName() { return name; }
    public String getRequiredInputField() { return requiredInputField; }
    public BigDecimal getMinAmount() { return minAmount; }
    public BigDecimal getMaxAmount() { return maxAmount; }
    public boolean isActive() { return active; }

    public void setName(String name) { this.name = name; }
    public void setRequiredInputField(String requiredInputField) { this.requiredInputField = requiredInputField; }
    public void setMinAmount(BigDecimal minAmount) { this.minAmount = minAmount; }
    public void setMaxAmount(BigDecimal maxAmount) { this.maxAmount = maxAmount; }
    public void setActive(boolean active) { this.active = active; }
}
