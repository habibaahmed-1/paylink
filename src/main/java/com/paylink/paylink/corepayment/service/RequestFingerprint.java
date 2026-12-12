package com.paylink.paylink.corepayment.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Map;
import java.util.TreeMap;

public final class RequestFingerprint {

    private RequestFingerprint() {
    }

    public static String of(InitiatePaymentCommand command) {
        Map<String, String> fields = command.fields() == null
                ? Map.of() : command.fields();
        String canonical = command.walletId() + "|"
                + command.serviceId() + "|"
                + command.billerAccountRef() + "|"
                + command.amount().stripTrailingZeros().toPlainString() + "|"
                + new TreeMap<>(fields);
        return sha256(canonical);
    }

    private static String sha256(String text) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(text.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}