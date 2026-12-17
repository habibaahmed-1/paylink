package com.paylink.paylink.integration;

import com.paylink.paylink.integration.pattern.adapter.ElectroCoAdapter;
import com.paylink.paylink.integration.ports.BillerInquiry;
import com.paylink.paylink.integration.ports.BillerPayment;
import org.junit.jupiter.api.Test;

import com.paylink.paylink.integration.ports.BillerOutcome;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ElectroCoAdapterIT {

    @Test
    void returnsElectricityBillForRequestedMeter() {
        var adapter = new ElectroCoAdapter("http://localhost:8081");
        var inquiry = new BillerInquiry(
                UUID.fromString("11111111-1111-1111-1111-111111111101"),
                Map.of("meterNumber", "12345678")
        );

        var bill = adapter.inquire(inquiry);

        assertEquals("12345678", bill.billerAccountRef());
        assertEquals(new BigDecimal("350.00"), bill.billAmount());
    }

    @Test
    void confirmsPaymentAndReturnsSameExternalReferenceOnStatusQuery() {
        var adapter = new ElectroCoAdapter("http://localhost:8081");
        String reference = "PAY-IT-" + UUID.randomUUID();

        var payment = new BillerPayment(
                reference,
                "12345678",
                new BigDecimal("350.00"),
                Map.of()
        );

        var submitted = adapter.submitPayment(payment);
        var checked = adapter.queryStatus(reference);

        assertEquals(BillerOutcome.Kind.CONFIRMED, submitted.kind());
        assertNotNull(submitted.externalReference());
        assertEquals(BillerOutcome.Kind.CONFIRMED, checked.kind());
        assertEquals(submitted.externalReference(), checked.externalReference());
    }

    @Test
    void timesOutThenFindsTheOriginalPayment() throws Exception {
        var payments = new java.util.concurrent.ConcurrentHashMap<String, String>();
        var server = com.sun.net.httpserver.HttpServer.create(new java.net.InetSocketAddress("127.0.0.1", 0), 0);
        server.setExecutor(java.util.concurrent.Executors.newCachedThreadPool());
        server.createContext("/v2/payments", exchange -> {
            if ("POST".equals(exchange.getRequestMethod())) {
                byte[] body = exchange.getRequestBody().readAllBytes();
                String text = new String(body, java.nio.charset.StandardCharsets.UTF_8);
                var m = java.util.regex.Pattern.compile("\"paymentRef\"\\s*:\\s*\"([^\"]+)\"").matcher(text);
                String ref = m.find() ? m.group(1) : "UNKNOWN";
                String resp = "{\"paymentRef\":\"" + ref + "\",\"providerReference\":\"EC-SLOW1\",\"status\":\"CONFIRMED\",\"reasonCode\":null,\"reasonMessage\":null}";
                payments.put(ref, resp);
                try {
                    Thread.sleep(11_500);
                } catch (InterruptedException ignored) {
                    Thread.currentThread().interrupt();
                }
                byte[] out = resp.getBytes(java.nio.charset.StandardCharsets.UTF_8);
                exchange.getResponseHeaders().add("Content-Type", "application/json");
                try {
                    exchange.sendResponseHeaders(200, out.length);
                    exchange.getResponseBody().write(out);
                } catch (java.io.IOException ignored) {
                    // Client already timed out at 10s as expected.
                } finally {
                    exchange.close();
                }
                return;
            }
            if ("GET".equals(exchange.getRequestMethod())) {
                String path = exchange.getRequestURI().getPath();
                String ref = path.substring("/v2/payments/".length());
                String resp = payments.get(ref);
                if (resp == null) {
                    exchange.sendResponseHeaders(404, -1);
                    exchange.close();
                    return;
                }
                byte[] out = resp.getBytes(java.nio.charset.StandardCharsets.UTF_8);
                exchange.getResponseHeaders().add("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, out.length);
                exchange.getResponseBody().write(out);
                exchange.close();
                return;
            }
            exchange.sendResponseHeaders(404, -1);
            exchange.close();
        });
        server.start();
        try {
            var adapter = new ElectroCoAdapter("http://127.0.0.1:" + server.getAddress().getPort());
            String reference = "PAY-TIMEOUT-" + UUID.randomUUID();

            var payment = new BillerPayment(
                    reference,
                    "12345678",
                    new BigDecimal("350.00"),
                    Map.of()
            );

            var submitted = adapter.submitPayment(payment);
            assertEquals(BillerOutcome.Kind.TIMEOUT, submitted.kind());

            var checked = adapter.queryStatus(reference);
            assertEquals(BillerOutcome.Kind.CONFIRMED, checked.kind());
            assertNotNull(checked.externalReference());
        } finally {
            server.stop(0);
        }
    }
}