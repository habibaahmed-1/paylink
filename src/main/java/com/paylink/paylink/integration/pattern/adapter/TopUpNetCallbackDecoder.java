package com.paylink.paylink.integration.pattern.adapter;

import com.paylink.paylink.integration.ports.BillerCallbackDecoder;
import com.paylink.paylink.integration.ports.BillerOutcome;
import com.paylink.paylink.integration.ports.CallbackEnvelope;
import com.paylink.paylink.integration.ports.VerifiedCallback;
import org.springframework.boot.json.JsonParserFactory;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Map;

public class TopUpNetCallbackDecoder implements BillerCallbackDecoder {

    @Override
    public VerifiedCallback decodeCallback(CallbackEnvelope envelope) {
        String body = envelope.body();
        Map<String, Object> fields = JsonParserFactory.getJsonParser().parseMap(body);

        String eventId = requiredText(fields, "eventId");
        String paymentReference = requiredText(fields, "paymentReference");
        String status = requiredText(fields, "status");

        BillerOutcome outcome = switch (status) {
            case "success" -> new BillerOutcome(
                    BillerOutcome.Kind.CONFIRMED, null, null, null
            );
            case "failed" -> new BillerOutcome(
                    BillerOutcome.Kind.REFUSED,
                    null,
                    requiredText(fields, "reasonCode"),
                    requiredText(fields, "reasonMessage")
            );
            default -> throw new IllegalArgumentException("Unsupported callback status: " + status);
        };
        return new VerifiedCallback("TopUpNet", paymentReference, eventId, sha256(body), outcome);
    }

    private static String requiredText(Map<String, Object> fields, String name) {
        if (fields.get(name) instanceof String value && !value.isBlank()) {
            return value;
        }
        throw new IllegalArgumentException("INVALID_CALLBACK: missing or invalid " + name);
    }

    private static String sha256(String body) {
        try {
            var digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(body.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}