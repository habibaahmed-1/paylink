package com.paylink.paylink.billercatalog.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "billers")
public class Biller {

    @Id
    @Column(length = 50)
    private String code;

    @Column(nullable = false, length = 100)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private ServiceCategory category;

    @Column(nullable = false)
    private boolean active = true;

    @Column(name = "promo_start")
    private Instant promoStart;

    @Column(name = "promo_end")
    private Instant promoEnd;

    protected Biller() {
    }

    public Biller(String code, String name, ServiceCategory category, boolean active) {
        this.code = code;
        this.name = name;
        this.category = category;
        this.active = active;
    }

    public String getCode() { return code; }
    public String getName() { return name; }
    public ServiceCategory getCategory() { return category; }
    public boolean isActive() { return active; }
    public Instant getPromoStart() { return promoStart; }
    public Instant getPromoEnd() { return promoEnd; }

    public void setName(String name) { this.name = name; }
    public void setCategory(ServiceCategory category) { this.category = category; }
    public void setActive(boolean active) { this.active = active; }
    public void setPromoWindow(Instant promoStart, Instant promoEnd) {
        this.promoStart = promoStart;
        this.promoEnd = promoEnd;
    }
}
