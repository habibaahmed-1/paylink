package com.paylink.paylink.billercatalog.repository;

import com.paylink.paylink.billercatalog.domain.Biller;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface BillerRepository extends JpaRepository<Biller, String> {
    List<Biller> findByActiveTrue();
}
