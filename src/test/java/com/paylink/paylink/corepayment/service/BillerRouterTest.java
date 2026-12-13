package com.paylink.paylink.corepayment.service;

import com.paylink.paylink.corepayment.domain.BillerCodeLookup;
import com.paylink.paylink.integration.ports.BillerAdapter;
import com.paylink.paylink.integration.ports.BillerBill;
import com.paylink.paylink.integration.ports.BillerInquiry;
import com.paylink.paylink.integration.ports.BillerOutcome;
import com.paylink.paylink.integration.ports.BillerPayment;
import com.paylink.paylink.corepayment.domain.ServiceDisabledException;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

class BillerRouterTest {

    private static final UUID ELECTRICITY = UUID.randomUUID();

    private static BillerAdapter adapterFor(String code) {
        return new BillerAdapter() {
            public String billerCode() { return code; }
            public BillerBill inquire(BillerInquiry request) { throw new UnsupportedOperationException(); }
            public BillerOutcome submitPayment(BillerPayment request) { throw new UnsupportedOperationException(); }
            public BillerOutcome queryStatus(String paymentReference) { throw new UnsupportedOperationException(); }
        };
    }

    @Test
    void routesAServiceToTheAdapterOfItsBiller() {
        BillerAdapter electro = adapterFor("ELECTRO_CO");
        BillerAdapter aqua = adapterFor("AQUA_CO");
        BillerCodeLookup lookup = id -> Optional.of("ELECTRO_CO");
        BillerRouter router = new BillerRouter(lookup, List.of(aqua, electro));

        assertSame(electro, router.apply(ELECTRICITY));
    }

    @Test
    void failsClearlyWhenTheBillerHasNoAdapter() {
        BillerRouter router = new BillerRouter(id -> Optional.of("GHOST_CO"), List.of(adapterFor("ELECTRO_CO")));

        assertThrows(IllegalStateException.class, () -> router.apply(ELECTRICITY));
    }

    @Test
    void rejectsAnUnknownOrInactiveService() {
        BillerRouter router = new BillerRouter(id -> Optional.empty(), List.of(adapterFor("ELECTRO_CO")));

        assertThrows(ServiceDisabledException.class, () -> router.apply(ELECTRICITY));
    }
}