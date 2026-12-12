package com.paylink.paylink.corepayment.support;

import com.paylink.paylink.integration.ports.BillerAdapter;
import com.paylink.paylink.integration.ports.BillerBill;
import com.paylink.paylink.integration.ports.BillerInquiry;
import com.paylink.paylink.integration.ports.BillerOutcome;
import com.paylink.paylink.integration.ports.BillerPayment;

public class FakeBillerAdapter implements BillerAdapter {

    public BillerOutcome nextOutcome =
            new BillerOutcome(BillerOutcome.Kind.CONFIRMED, "EC-9001", null, null);
    public int submitCalls = 0;
    public BillerPayment lastRequest;

    @Override
    public String billerCode() {
        return "FAKE";
    }

    @Override
    public BillerBill inquire(BillerInquiry request) {
        return null;
    }

    @Override
    public BillerOutcome submitPayment(BillerPayment request) {
        submitCalls++;
        lastRequest = request;
        return nextOutcome;
    }

    @Override
    public BillerOutcome queryStatus(String paymentReference) {
        return nextOutcome;
    }
}