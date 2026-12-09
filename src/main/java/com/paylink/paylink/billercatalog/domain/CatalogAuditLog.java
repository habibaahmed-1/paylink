package com.paylink.paylink.billercatalog.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "catalog_audit_logs")
public class CatalogAuditLog {

    @Id
    private UUID id;

    @Column(nullable = false, length = 100)
    private String actor;

    @Column(nullable = false, length = 80)
    private String action;

    @Column(name = "target_id", nullable = false, length = 100)
    private String targetId;

    @Column(length = 500)
    private String details;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected CatalogAuditLog() {
    }

    public CatalogAuditLog(String actor, String action, String targetId, String details) {
        this.id = UUID.randomUUID();
        this.actor = actor != null ? actor : "ADMIN";
        this.action = action;
        this.targetId = targetId;
        this.details = details;
        this.createdAt = Instant.now();
    }

    public UUID getId() { return id; }
    public String getActor() { return actor; }
    public String getAction() { return action; }
    public String getTargetId() { return targetId; }
    public String getDetails() { return details; }
    public Instant getCreatedAt() { return createdAt; }
}
