package com.paylink.paylink.billercatalog.service;

import com.paylink.paylink.billercatalog.domain.CatalogAuditLog;
import com.paylink.paylink.billercatalog.repository.CatalogAuditLogRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class CatalogAuditService {

    private final CatalogAuditLogRepository auditRepository;

    public CatalogAuditService(CatalogAuditLogRepository auditRepository) {
        this.auditRepository = auditRepository;
    }

    @Transactional
    public void record(String actor, String action, String targetId, String details) {
        auditRepository.save(new CatalogAuditLog(actor, action, targetId, details));
    }

    @Transactional(readOnly = true)
    public List<CatalogAuditLog> listAll() {
        return auditRepository.findAll();
    }
}
