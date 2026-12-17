package com.paylink.paylink.integration.pattern.adapter;

import com.paylink.paylink.integration.ports.BillerAdapter;
import com.paylink.paylink.integration.ports.BillerBill;
import com.paylink.paylink.integration.ports.BillerInquiry;
import com.paylink.paylink.integration.ports.BillerOutcome;
import com.paylink.paylink.integration.ports.BillerPayment;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

import java.net.SocketTimeoutException;
import java.net.http.HttpTimeoutException;

@Component
public class TopUpNetAdapter implements BillerAdapter {

    private static final int TIMEOUT_MS = 10_000;

    private final RestClient client;
    private final JsonMapper jsonMapper = JsonMapper.builder().build();

    @Autowired
    public TopUpNetAdapter(
            @Value("${paylink.billers.topupnet.base-url:${TOPUPNET_BASE_URL:http://localhost:8083}}") String baseUrl
    ) {
        this(RestClient.builder().requestFactory(timeoutRequestFactory()), baseUrl);
    }

    public TopUpNetAdapter(RestClient.Builder builder, String baseUrl) {
        this.client = builder.baseUrl(baseUrl).build();
    }

    private static SimpleClientHttpRequestFactory timeoutRequestFactory() {
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(TIMEOUT_MS);
        factory.setReadTimeout(TIMEOUT_MS);
        return factory;
    }

    @Override
    public String billerCode() {
        return "TOPUP_NET";
    }

    @Override
    public BillerBill inquire(BillerInquiry request) {
        throw new UnsupportedOperationException("TopUpNet does not provide bill inquiry");
    }

    @Override
    public BillerOutcome submitPayment(BillerPayment payment) {
        var body = new TopUpRequest(
                payment.paymentReference(),
                payment.billerAccountRef(),
                payment.billAmount().toPlainString()
        );

        try {
            byte[] bodyBytes = jsonMapper.writeValueAsBytes(body);
            ResponseEntity<TopUpResponse> response = client.post()
                    .uri("/v1/topups")
                    .contentType(MediaType.APPLICATION_JSON)
                    .contentLength(bodyBytes.length)
                    .body(bodyBytes)
                    .retrieve()
                    .toEntity(TopUpResponse.class);

            TopUpResponse result = response.getBody();
            if (response.getStatusCode() == HttpStatus.ACCEPTED
                    && matchesReference(result, payment.paymentReference())
                    && "accepted".equals(result.status())) {
                return outcome(BillerOutcome.Kind.PENDING);
            }

            return outcome(BillerOutcome.Kind.TRANSPORT_ERROR);
        } catch (JacksonException | RestClientException ex) {
            if (ex instanceof RestClientException rce) {
                return connectionFailure(rce);
            }
            return outcome(BillerOutcome.Kind.TRANSPORT_ERROR);
        }
    }

    @Override
    public BillerOutcome queryStatus(String paymentReference) {
        try {
            TopUpResponse result = client.get()
                    .uri("/v1/topups/{ref}/status", paymentReference)
                    .retrieve()
                    .body(TopUpResponse.class);

            if (!matchesReference(result, paymentReference) || result.status() == null) {
                return outcome(BillerOutcome.Kind.TRANSPORT_ERROR);
            }

            return switch (result.status()) {
                case "accepted" -> outcome(BillerOutcome.Kind.PENDING);
                case "success" -> outcome(BillerOutcome.Kind.CONFIRMED);
                case "failed" -> outcome(BillerOutcome.Kind.REFUSED);
                default -> outcome(BillerOutcome.Kind.TRANSPORT_ERROR);
            };
        } catch (RestClientException ex) {
            return connectionFailure(ex);
        }
    }

    private static boolean matchesReference(TopUpResponse response, String expected) {
        return response != null
                && expected != null
                && expected.equals(response.paymentReference());
    }

    private static BillerOutcome connectionFailure(RestClientException ex) {
        if (ex.contains(SocketTimeoutException.class) || ex.contains(HttpTimeoutException.class)) {
            return outcome(BillerOutcome.Kind.TIMEOUT);
        }
        return outcome(BillerOutcome.Kind.TRANSPORT_ERROR);
    }

    private static BillerOutcome outcome(BillerOutcome.Kind kind) {
        return new BillerOutcome(kind, null, null, null);
    }

    private record TopUpRequest(String paymentReference, String mobileNumber, String amount) {}

    private record TopUpResponse(String paymentReference, String status) {}
}