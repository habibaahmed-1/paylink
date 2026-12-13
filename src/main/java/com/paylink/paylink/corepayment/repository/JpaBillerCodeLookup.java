package com.paylink.paylink.corepayment.repository;

import com.paylink.paylink.billercatalog.domain.BillerServiceItem;
import com.paylink.paylink.corepayment.domain.BillerCodeLookup;
import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Component;

import java.util.Optional;
import java.util.UUID;

@Component
public class JpaBillerCodeLookup implements BillerCodeLookup {

    private final EntityManager entityManager;

    public JpaBillerCodeLookup(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    @Override
    public Optional<String> activeBillerCodeFor(UUID serviceId) {
        BillerServiceItem item = entityManager.find(BillerServiceItem.class, serviceId);
        if (item == null || !item.isActive()) {
            return Optional.empty();
        }
        return Optional.of(item.getBillerCode());
    }
}