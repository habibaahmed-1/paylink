package com.paylink.paylink.integration.repository;

import com.paylink.paylink.corepayment.domain.Payment;
import com.paylink.paylink.integration.service.DailyReconciliationService.PaymentRecord;
import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

@Repository
public class ReconciliationPaymentReader {

    private final EntityManager entityManager;

    public ReconciliationPaymentReader(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    @Transactional(readOnly = true)
    public List<PaymentRecord> findForReportingDay(
            String billerCode,
            LocalDate businessDate,
            ZoneId reportingZone
    ) {
        Instant start = businessDate.atStartOfDay(reportingZone).toInstant();
        Instant end = businessDate.plusDays(1).atStartOfDay(reportingZone).toInstant();

        return entityManager.createQuery("""
                        select p from Payment p
                        where p.billerCode = :billerCode
                          and p.createdAt >= :start
                          and p.createdAt < :end
                        order by p.paymentReference
                        """, Payment.class)
                .setParameter("billerCode", billerCode)
                .setParameter("start", start)
                .setParameter("end", end)
                .getResultList()
                .stream()
                .map(payment -> new PaymentRecord(
                        billerCode,
                        businessDate,
                        payment.getPaymentReference(),
                        payment.getStatus()
                ))
                .toList();
    }
}