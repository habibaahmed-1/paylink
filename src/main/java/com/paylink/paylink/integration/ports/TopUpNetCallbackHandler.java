package com.paylink.paylink.integration.ports;

@FunctionalInterface
public interface TopUpNetCallbackHandler {

    void handle(VerifiedCallback callback);
}