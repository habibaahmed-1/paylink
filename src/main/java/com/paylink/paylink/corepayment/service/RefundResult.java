package com.paylink.paylink.corepayment.service;

import com.paylink.paylink.corepayment.domain.RefundRequest;

public record RefundResult(RefundRequest request, String reasonCode) {

    public static RefundResult ok(RefundRequest request) {
        return new RefundResult(request, null);
    }

    public static RefundResult failed(String reasonCode) {
        return new RefundResult(null, reasonCode);
    }

    public boolean isSuccess() {
        return reasonCode == null;
    }
}