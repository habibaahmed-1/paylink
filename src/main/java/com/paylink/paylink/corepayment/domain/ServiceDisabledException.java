package com.paylink.paylink.corepayment.domain;

public class ServiceDisabledException extends IllegalArgumentException {

    public ServiceDisabledException(String message) {
        super(message);
    }
}