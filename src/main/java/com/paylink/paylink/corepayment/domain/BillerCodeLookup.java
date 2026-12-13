package com.paylink.paylink.corepayment.domain;

import java.util.Optional;
import java.util.UUID;

public interface BillerCodeLookup {
    Optional<String> activeBillerCodeFor(UUID serviceId);
}