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
@Table(name = "refund_requests")
public class RefundRequest {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "refund_reference", nullable = false, unique = true, length = 64)
    private String refundReference;

    @Column(name = "payment_reference", nullable = false, length = 64)
    private String paymentReference;

    @Column(name = "customer_id", nullable = false)
    private Long customerId;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal amount;

    @Column(length = 500)
    private String reason;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private RefundStatus status = RefundStatus.PENDING;

    @Column(name = "decided_by", length = 100)
    private String decidedBy;

    @Column(name = "decision_note", length = 500)
    private String decisionNote;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "decided_at")
    private Instant decidedAt;

    protected RefundRequest() {
    }

    public RefundRequest(String refundReference, String paymentReference, Long customerId,
                         BigDecimal amount, String reason, Instant createdAt) {
        if (amount == null || amount.signum() <= 0) {
            throw new IllegalArgumentException("Refund amount must be positive");
        }
        this.refundReference = refundReference;
        this.paymentReference = paymentReference;
        this.customerId = customerId;
        this.amount = amount;
        this.reason = reason;
        this.createdAt = createdAt;
    }

    public void approve(String decidedBy, Instant at) {
        requirePending();
        this.status = RefundStatus.APPROVED;
        this.decidedBy = decidedBy;
        this.decidedAt = at;
    }

    public void reject(String decidedBy, String note, Instant at) {
        requirePending();
        this.status = RefundStatus.REJECTED;
        this.decidedBy = decidedBy;
        this.decisionNote = note;
        this.decidedAt = at;
    }

    private void requirePending() {
        if (status != RefundStatus.PENDING) {
            throw new IllegalStateException("Refund request is already " + status);
        }
    }

    public String getRefundReference() { return refundReference; }
    public String getPaymentReference() { return paymentReference; }
    public Long getCustomerId() { return customerId; }
    public BigDecimal getAmount() { return amount; }
    public String getReason() { return reason; }
    public RefundStatus getStatus() { return status; }
    public String getDecidedBy() { return decidedBy; }
    public String getDecisionNote() { return decisionNote; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getDecidedAt() { return decidedAt; }
}