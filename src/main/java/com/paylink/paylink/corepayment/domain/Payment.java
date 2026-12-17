package com.paylink.paylink.corepayment.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "payments")
public class Payment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "payment_reference", nullable = false, unique = true, length = 64)
    private String paymentReference;

    @Column(name = "wallet_id", nullable = false)
    private Long walletId;

    @Column(name = "customer_id", nullable = false)
    private Long customerId;

    @Column(name = "biller_code", length = 64)
    private String billerCode;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal amount;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal fee;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private PaymentStatus status = PaymentStatus.INITIATED;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "idempotency_key", length = 100)
    private String idempotencyKey;

    @Column(name = "request_fingerprint", length = 64)
    private String requestFingerprint;

    @Column(name = "reason_code", length = 64)
    private String reasonCode;

    @Column(name = "agent_commission", nullable = false, precision = 19, scale = 2)
    private BigDecimal agentCommission = BigDecimal.ZERO;

    @Column(name = "agent_wallet_id")
    private Long agentWalletId;

    @Column(name = "status_changed_at", nullable = false)
    private Instant statusChangedAt = Instant.now();
    
    protected Payment() {
        // required by JPA
    }

    public Payment(String paymentReference, Long walletId, Long customerId,
                   BigDecimal amount, BigDecimal fee) {
        if (paymentReference == null || paymentReference.isBlank()) {
            throw new IllegalArgumentException("Payment reference is required");
        }
        if (walletId == null) {
            throw new IllegalArgumentException("Wallet is required");
        }
        if (customerId == null) {
            throw new IllegalArgumentException("Customer is required");
        }
        if (amount == null || amount.signum() <= 0) {
            throw new IllegalArgumentException("Amount must be positive");
        }
        if (fee == null || fee.signum() < 0) {
            throw new IllegalArgumentException("Fee must not be negative");
        }
        this.paymentReference = paymentReference;
        this.walletId = walletId;
        this.customerId = customerId;
        this.amount = amount;
        this.fee = fee;
    }

    public Long getCustomerId() {
        return customerId;
    }
    
    public Long getId() {
        return id;
    }
    
    public String getPaymentReference() {
        return paymentReference;
    }
    
    public Long getWalletId() {
        return walletId;
    }

    public String getBillerCode() {
        return billerCode;
    }
    
    public Instant getStatusChangedAt() {
        return statusChangedAt;
    }
    public void assignBillerCode(String billerCode) {
        if (billerCode == null || billerCode.isBlank() || billerCode.length() > 64) {
            throw new IllegalArgumentException("Biller code must contain 1 to 64 characters");
        }
        if (this.billerCode != null && !this.billerCode.equals(billerCode)) {
            throw new IllegalStateException("Payment already belongs to another biller");
        }
        this.billerCode = billerCode;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public BigDecimal getFee() {
        return fee;
    }

    public PaymentStatus getStatus() {
        return status;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public BigDecimal totalToHold() {
        return amount.add(fee);
    }

    public void moveTo(PaymentStatus next) {
        moveTo(next, Instant.now());
    }

    public void moveTo(PaymentStatus next, Instant at) {
        if (!status.canMoveTo(next)) {
            throw new IllegalStateException(
                    "Cannot move payment from " + status + " to " + next);
        }
        this.status = next;
        this.statusChangedAt = at;
    }

    public void attachIdempotency(String idempotencyKey, String requestFingerprint) {
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            throw new IllegalArgumentException("Idempotency key is required");
        }
        this.idempotencyKey = idempotencyKey;
        this.requestFingerprint = requestFingerprint;
    }

    public String getIdempotencyKey() {
        return idempotencyKey;
    }

    public String getRequestFingerprint() {
        return requestFingerprint;
    }

    public void recordReason(String reasonCode) {
        this.reasonCode = reasonCode;
    }

    public String getReasonCode() {
        return reasonCode;
    }

    public void assignAgentCommission(BigDecimal commission, Long agentWalletId) {
        if (commission != null && commission.signum() > 0 && agentWalletId != null) {
            this.agentCommission = commission;
            this.agentWalletId = agentWalletId;
        }
    }

    public BigDecimal getAgentCommission() {
        return agentCommission == null ? BigDecimal.ZERO : agentCommission;
    }

    public Long getAgentWalletId() {
        return agentWalletId;
    }
}