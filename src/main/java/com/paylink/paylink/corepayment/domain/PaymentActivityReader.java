package com.paylink.paylink.corepayment.domain;

import java.time.Instant;

public interface PaymentActivityReader {

    int countPaymentsSince(Long walletId, Instant since);
}