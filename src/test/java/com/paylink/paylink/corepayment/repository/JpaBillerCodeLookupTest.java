package com.paylink.paylink.corepayment.repository;

import com.paylink.paylink.billercatalog.domain.BillerServiceItem;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
@Transactional
class JpaBillerCodeLookupTest {

    @Autowired
    private JpaBillerCodeLookup lookup;

    @Autowired
    private EntityManager entityManager;

    private UUID saveService(String billerCode, boolean active) {
        UUID id = UUID.randomUUID();
        entityManager.persist(new BillerServiceItem(id, billerCode, "Test service",
                "meterNumber", new BigDecimal("1.00"), new BigDecimal("1000.00"), active));
        entityManager.flush();
        return id;
    }

    @Test
    void findsTheBillerOfAnActiveService() {
        UUID id = saveService("ELECTRO_CO", true);

        assertEquals("ELECTRO_CO", lookup.activeBillerCodeFor(id).orElseThrow());
    }

    @Test
    void ignoresAnInactiveService() {
        UUID id = saveService("ELECTRO_CO", false);

        assertTrue(lookup.activeBillerCodeFor(id).isEmpty());
    }

    @Test
    void returnsNothingForAnUnknownService() {
        assertTrue(lookup.activeBillerCodeFor(UUID.randomUUID()).isEmpty());
    }
}