package com.paylink.paylink.integration;

import com.paylink.paylink.integration.pattern.adapter.TopUpNetAdapter;
import com.paylink.paylink.integration.ports.BillerOutcome;
import com.paylink.paylink.integration.ports.BillerPayment;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class TopUpNetAdapterIT {

    private static final String BASE_URL = "http://localhost:8083";
    private static final String REFERENCE = "PAY-3001";

    private MockRestServiceServer server;
    private TopUpNetAdapter adapter;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        adapter = new TopUpNetAdapter(builder, BASE_URL);
    }

    @Test
    void sendsTheContractFieldsAndKeepsAcceptedPaymentPending() {
        server.expect(requestTo(BASE_URL + "/v1/topups"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(content().json("""
                        {
                          "paymentReference": "PAY-3001",
                          "mobileNumber": "01000000001",
                          "amount": "50.00"
                        }
                        """, true))
                .andRespond(withStatus(HttpStatus.ACCEPTED)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body("""
                                {"paymentReference":"PAY-3001","status":"accepted"}
                                """));

        var payment = new BillerPayment(
                REFERENCE, "01000000001", new BigDecimal("50.00"), Map.of()
        );

        assertEquals(BillerOutcome.Kind.PENDING, adapter.submitPayment(payment).kind());
        server.verify();
    }

    @Test
    void keepsAcceptedStatusPending() {
        assertStatus(REFERENCE, "accepted", BillerOutcome.Kind.PENDING);
    }

    @Test
    void confirmsSuccessfulStatus() {
        assertStatus(REFERENCE, "success", BillerOutcome.Kind.CONFIRMED);
    }

    @Test
    void mapsFailedStatusToRefused() {
        assertStatus(REFERENCE, "failed", BillerOutcome.Kind.REFUSED);
    }

    @Test
    void rejectsStatusForAnotherPayment() {
        assertStatus("PAY-OTHER", "success", BillerOutcome.Kind.TRANSPORT_ERROR);
    }

    private void assertStatus(String returnedReference, String status, BillerOutcome.Kind expected) {
        String json = """
                {"paymentReference":"%s","status":"%s"}
                """.formatted(returnedReference, status);

        server.expect(requestTo(BASE_URL + "/v1/topups/" + REFERENCE + "/status"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(json, MediaType.APPLICATION_JSON));

        assertEquals(expected, adapter.queryStatus(REFERENCE).kind());
        server.verify();
    }
}