package com.paylink.paylink.corepayment.repository;

import com.paylink.paylink.corepayment.domain.RefundRequest;
import com.paylink.paylink.corepayment.domain.RefundStatus;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
@Transactional
class JpaRefundRequestAdapterTest {

    @Autowired
    private JpaRefundRequestAdapter adapter;

    private RefundRequest request(String paymentReference) {
        return new RefundRequest("RF-" + UUID.randomUUID(), paymentReference, 7L,
                new BigDecimal("352.50"), "reason", Instant.now());
    }

    @Test
    void savesAndFindsByRefundReference() {
        RefundRequest saved = adapter.save(request("PAY-T1"));

        assertEquals(saved.getRefundReference(),
                adapter.findByRefundReference(saved.getRefundReference()).orElseThrow().getRefundReference());
    }

    @Test
    void findsOnlyActiveRequestsOfAPayment() {
        RefundRequest rejected = request("PAY-T2");
        rejected.reject("support-1", "no", Instant.now());
        adapter.save(rejected);
        assertTrue(adapter.findActiveByPaymentReference("PAY-T2").isEmpty());

        RefundRequest pending = adapter.save(request("PAY-T2"));
        assertEquals(RefundStatus.PENDING,
                adapter.findActiveByPaymentReference("PAY-T2").orElseThrow().getStatus());
        assertEquals(pending.getRefundReference(),
                adapter.findActiveByPaymentReference("PAY-T2").orElseThrow().getRefundReference());
    }
}