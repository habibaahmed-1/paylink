package com.paylink.paylink.integration.ports;

public interface BillerAdapter {
    String billerCode();

    BillerBill inquire(BillerInquiry request);

    BillerOutcome submitPayment(BillerPayment request);

    BillerOutcome queryStatus(String paymentReference);
}