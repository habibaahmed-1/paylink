package com.paylink.paylink.billercatalog.repository;

import com.paylink.paylink.billercatalog.domain.SystemLimitConfig;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SystemLimitConfigRepository extends JpaRepository<SystemLimitConfig, String> {
}
