package com.paylink.paylink.billercatalog.repository;

import com.paylink.paylink.billercatalog.domain.ServiceFeeConfig;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface ServiceFeeConfigRepository extends JpaRepository<ServiceFeeConfig, UUID> {
}
