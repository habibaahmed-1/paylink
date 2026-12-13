package com.paylink.paylink.integration.pattern.adapter;

import com.paylink.paylink.integration.ports.BillerAdapter;
import com.paylink.paylink.integration.ports.BillerBill;
import com.paylink.paylink.integration.ports.BillerInquiry;
import com.paylink.paylink.integration.ports.BillerOutcome;
import com.paylink.paylink.integration.ports.BillerPayment;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.http.client.BufferingClientHttpRequestFactory;

import java.math.BigDecimal;
import java.net.SocketTimeoutException;

@Component
public class ElectroCoAdapter implements BillerAdapter {

    private final RestClient client;

    public ElectroCoAdapter(
            @Value("${ELECTROCO_BASE_URL:http://localhost:8081}") String baseUrl
    ) {
        var requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(10_000);
        requestFactory.setReadTimeout(10_000);

        client = RestClient.builder()
                .baseUrl(baseUrl)
                .requestFactory(new BufferingClientHttpRequestFactory(requestFactory))
                .build();
    }

    @Override
    public String billerCode() {
        return "ELECTRO_CO";
    }

    @Override
    public BillerBill inquire(BillerInquiry request) {
        String meter = request.fields().get("meterNumber");
        if (meter == null || meter.isBlank()) {
            throw new IllegalArgumentException("meterNumber is required");
        }

        BillResponse bill;
        try {
            bill = client.get()
                    .uri("/v1/bills?meterNumber={meter}", meter)
                    .retrieve()
                    .body(BillResponse.class);
        } catch (RestClientException ex) {
            throw new IllegalStateException("INQUIRY_UNAVAILABLE", ex);
        }

        if (bill == null || !meter.equals(bill.meterNumber())
                || bill.amountDue() == null || !"EGP".equals(bill.currency())) {
            throw new IllegalStateException("INQUIRY_UNAVAILABLE: invalid ElectroCo response");
        }

        return new BillerBill(bill.meterNumber(), bill.amountDue());
    }

    @Override
    public BillerOutcome submitPayment(BillerPayment payment) {
        var body = new PaymentRequest(
                payment.paymentReference(),
                payment.billerAccountRef(),
                payment.billAmount().toPlainString(),
                "EGP"
        );

        var request = client.post()
                .uri("/v1/payments")
                .contentType(MediaType.APPLICATION_JSON)
                .body(body);

        return readOutcome(request, payment.paymentReference());
    }

    @Override
    public BillerOutcome queryStatus(String paymentReference) {
        var request = client.get()
                .uri("/v1/payments/{ref}/status", paymentReference);

        return readOutcome(request, paymentReference);
    }

    private BillerOutcome readOutcome(
            RestClient.RequestHeadersSpec<?> request, String expectedReference
    ) {
        try {
            PaymentResponse response = request.retrieve().body(PaymentResponse.class);
            return mapOutcome(response, expectedReference);
        } catch (ResourceAccessException ex) {
            if (ex.getMostSpecificCause() instanceof SocketTimeoutException) {
                return new BillerOutcome(BillerOutcome.Kind.TIMEOUT, null, null, null);
            }
            return transportError();
        } catch (RestClientResponseException ex) {
            // The mock sends HTTP 502 with a JSON body when it explicitly refuses payment.
            if (ex.getStatusCode().value() == 502) {
                try {
                    PaymentResponse response = ex.getResponseBodyAs(PaymentResponse.class);
                    if (response != null && "FAILED".equals(response.status())) {
                        return mapOutcome(response, expectedReference);
                    }
                } catch (RestClientException unreadableResponse) {
                    return transportError();
                }
            }
            return transportError();
        } catch (RestClientException ex) {
            if (ex.contains(SocketTimeoutException.class)) {
                return new BillerOutcome(BillerOutcome.Kind.TIMEOUT, null, null, null);
            }
            return transportError();
        }
    }

    private BillerOutcome mapOutcome(PaymentResponse response, String expectedReference) {
        if (response == null || !expectedReference.equals(response.paymentReference())) {
            return transportError();
        }

        if ("CONFIRMED".equals(response.status())) {
            return new BillerOutcome(
                    BillerOutcome.Kind.CONFIRMED, response.externalReference(), null, null
            );
        }

        if ("FAILED".equals(response.status())) {
            return new BillerOutcome(
                    BillerOutcome.Kind.REFUSED, response.externalReference(),
                    "FAILED", "ElectroCo refused the payment."
            );
        }

        return transportError();
    }

    private BillerOutcome transportError() {
        return new BillerOutcome(BillerOutcome.Kind.TRANSPORT_ERROR, null, null, null);
    }

    private record BillResponse(String meterNumber, BigDecimal amountDue, String currency) {}

    private record PaymentRequest(
            String paymentReference, String meterNumber, String amount, String currency
    ) {}

    private record PaymentResponse(
            String paymentReference, String externalReference, String status
    ) {}
}