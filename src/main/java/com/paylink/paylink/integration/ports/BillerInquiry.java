package com.paylink.paylink.integration.ports;

import java.util.Map;
import java.util.UUID;

public record BillerInquiry(UUID serviceId, Map<String, String> fields) {
}