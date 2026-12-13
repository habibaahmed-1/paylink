package com.paylink.paylink.integration.ports;

import java.util.Map;

public record CallbackEnvelope(String body, Map<String, String> headers) {
}