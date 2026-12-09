package com.paylink.paylink.integration.ports;

import java.math.BigDecimal;

public record BillerBill(String billerAccountRef, BigDecimal billAmount) {
}