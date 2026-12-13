package com.paylink.paylink.corepayment.api;

import java.util.List;

public record PaymentListResponse(boolean success, String code, List<PaymentResponse> payments) {
}