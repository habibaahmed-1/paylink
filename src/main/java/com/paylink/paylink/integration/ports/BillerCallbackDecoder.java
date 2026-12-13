package com.paylink.paylink.integration.ports;

public interface BillerCallbackDecoder {
    VerifiedCallback decodeCallback(CallbackEnvelope envelope);
}