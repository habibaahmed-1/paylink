package com.paylink.paylink.billercatalog.repository;

import com.paylink.paylink.billercatalog.domain.CatalogAuditLog;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface CatalogAuditLogRepository extends JpaRepository<CatalogAuditLog, UUID> {
}
