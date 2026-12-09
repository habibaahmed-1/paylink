package com.paylink.paylink.billercatalog.repository;

import com.paylink.paylink.billercatalog.domain.BillerServiceItem;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface BillerServiceItemRepository extends JpaRepository<BillerServiceItem, UUID> {
    List<BillerServiceItem> findByBillerCodeAndActiveTrue(String billerCode);
    List<BillerServiceItem> findByBillerCode(String billerCode);
    Optional<BillerServiceItem> findByServiceIdAndActiveTrue(UUID serviceId);
}
