package com.paylink.paylink.corepayment.service;

import com.paylink.paylink.corepayment.domain.BillerCodeLookup;
import com.paylink.paylink.corepayment.domain.ServiceDisabledException;
import com.paylink.paylink.integration.ports.BillerAdapter;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;

public class BillerRouter implements Function<UUID, BillerAdapter> {

    private final BillerCodeLookup lookup;
    private final Map<String, BillerAdapter> adaptersByCode = new HashMap<>();

    public BillerRouter(BillerCodeLookup lookup, List<BillerAdapter> adapters) {
        this.lookup = lookup;
        for (BillerAdapter adapter : adapters) {
            adaptersByCode.put(adapter.billerCode(), adapter);
        }
    }

    @Override
    public BillerAdapter apply(UUID serviceId) {
        String code = lookup.activeBillerCodeFor(serviceId)
                .orElseThrow(() -> new ServiceDisabledException("Unknown or inactive service"));
        BillerAdapter adapter = adaptersByCode.get(code);
        if (adapter == null) {
            throw new IllegalStateException("No adapter registered for biller " + code);
        }
        return adapter;
    }
}