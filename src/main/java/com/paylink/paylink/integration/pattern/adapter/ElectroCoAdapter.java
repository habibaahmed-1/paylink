
package com.paylink.paylink.integration.pattern.adapter;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

import com.paylink.paylink.integration.ports.BillerAdapter;
import com.paylink.paylink.integration.ports.BillerBill;
import com.paylink.paylink.integration.ports.BillerInquiry;
import com.paylink.paylink.integration.ports.BillerOutcome;
import com.paylink.paylink.integration.ports.BillerPayment;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.util.UriUtils;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.RoundingMode;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.HexFormat;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

@Component
public class ElectroCoAdapter implements BillerAdapter {

    private static final String DEFAULT_TEST_SECRET =
            "local-electroco-development-secret";

    private static final byte[] EMPTY_BODY = new byte[0];

    private final RestClient client;
    private final String signingSecret;
    private final JsonMapper objectMapper;

    @Autowired
    public ElectroCoAdapter(
            @Value("${paylink.billers.electroco.base-url:${ELECTROCO_BASE_URL:http://localhost:8081}}") String baseUrl,
            @Value("${ELECTROCO_SIGNING_SECRET:local-electroco-development-secret}")
            String signingSecret,
            JsonMapper objectMapper
    ) {
        if (signingSecret == null || signingSecret.isBlank()) {
            throw new IllegalArgumentException(
                    "ElectroCo signing secret is required"
            );
        }

        this.signingSecret = signingSecret;
        this.objectMapper = objectMapper;

        var requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(10_000);
        requestFactory.setReadTimeout(10_000);

        this.client = RestClient.builder()
                .baseUrl(baseUrl)
                .requestFactory(requestFactory)
                .build();
    }

    // Preserves compatibility with existing integration tests.
    public ElectroCoAdapter(String baseUrl) {
        this(
                baseUrl,
                DEFAULT_TEST_SECRET,
                JsonMapper.builder().build()
        );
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

        String path = "/v2/bills?meterId="
                + UriUtils.encodeQueryParam(
                meter,
                StandardCharsets.UTF_8
        );

        BillResponse bill;

        try {
            bill = client.get()
                    .uri(path)
                    .headers(headers ->
                            headers.addAll(
                                    signedHeaders("GET", path, EMPTY_BODY)
                            )
                    )
                    .retrieve()
                    .body(BillResponse.class);

        } catch (RestClientException ex) {
            throw new IllegalStateException(
                    "INQUIRY_UNAVAILABLE", ex
            );
        }

        if (bill == null
                || !meter.equals(bill.meterId())
                || bill.amountPiasters() == null
                || bill.amountPiasters().signum() < 0
                || !"EGP".equals(bill.currency())) {

            throw new IllegalStateException(
                    "INQUIRY_UNAVAILABLE: invalid ElectroCo v2 response"
            );
        }

        BigDecimal amount = new BigDecimal(
                bill.amountPiasters(), 2
        );

        return new BillerBill(bill.meterId(), amount);
    }

    @Override
    public BillerOutcome submitPayment(BillerPayment payment) {

        BigInteger amountPiasters = toPiasters(
                payment.billAmount()
        );

        PaymentRequest body = new PaymentRequest(
                payment.paymentReference(),
                payment.billerAccountRef(),
                amountPiasters,
                "EGP"
        );

        byte[] bodyBytes = toJsonBytes(body);
        String path = "/v2/payments";

        var request = client.post()
                .uri(path)
                .contentType(MediaType.APPLICATION_JSON)
                .headers(headers ->
                        headers.addAll(
                                signedHeaders("POST", path, bodyBytes)
                        )
                )
                .body(bodyBytes);

        return readOutcome(
                request,
                payment.paymentReference()
        );
    }

    @Override
    public BillerOutcome queryStatus(String paymentReference) {

        String path = "/v2/payments/"
                + UriUtils.encodePathSegment(
                paymentReference,
                StandardCharsets.UTF_8
        );

        var request = client.get()
                .uri(path)
                .headers(headers ->
                        headers.addAll(
                                signedHeaders("GET", path, EMPTY_BODY)
                        )
                );

        return readOutcome(request, paymentReference);
    }

    private BigInteger toPiasters(BigDecimal amount) {

        if (amount == null || amount.signum() <= 0) {
            throw new IllegalArgumentException(
                    "Payment amount must be positive"
            );
        }

        return amount.movePointRight(2)
                .setScale(0, RoundingMode.UNNECESSARY)
                .toBigIntegerExact();
    }

    private byte[] toJsonBytes(Object value) {

        try {
            return objectMapper.writeValueAsBytes(value);

        } catch (JacksonException ex) {
            throw new IllegalStateException(
                    "Could not serialize ElectroCo request",
                    ex
            );
        }
    }

    private HttpHeaders signedHeaders(
            String method,
            String path,
            byte[] body
    ) {
        long timestamp = Instant.now().getEpochSecond();

        String canonical = timestamp
                + "\n" + method
                + "\n" + path
                + "\n" + new String(
                body,
                StandardCharsets.UTF_8
        );

        HttpHeaders headers = new HttpHeaders();

        headers.set(
                "X-ElectroCo-Timestamp",
                String.valueOf(timestamp)
        );

        headers.set(
                "X-ElectroCo-Signature",
                calculateSignature(canonical)
        );

        return headers;
    }

    private String calculateSignature(String canonical) {

        try {
            Mac mac = Mac.getInstance("HmacSHA256");

            mac.init(
                    new SecretKeySpec(
                            signingSecret.getBytes(
                                    StandardCharsets.UTF_8
                            ),
                            "HmacSHA256"
                    )
            );

            byte[] hash = mac.doFinal(
                    canonical.getBytes(StandardCharsets.UTF_8)
            );

            return HexFormat.of().formatHex(hash);

        } catch (Exception ex) {
            throw new IllegalStateException(
                    "Could not sign ElectroCo request",
                    ex
            );
        }
    }

    private BillerOutcome readOutcome(
            RestClient.RequestHeadersSpec<?> request,
            String expectedReference
    ) {

        try {
            PaymentResponse response =
                    request.retrieve().body(PaymentResponse.class);

            return mapOutcome(response, expectedReference);

        } catch (ResourceAccessException ex) {

            if (ex.getMostSpecificCause()
                    instanceof SocketTimeoutException) {

                return new BillerOutcome(
                        BillerOutcome.Kind.TIMEOUT,
                        null,
                        null,
                        null
                );
            }

            return transportError();

        } catch (RestClientResponseException ex) {

            if (ex.getStatusCode().value() == 502) {
                try {
                    PaymentResponse response =
                            ex.getResponseBodyAs(PaymentResponse.class);

                    if (response != null
                            && "FAILED".equals(response.status())) {

                        return mapOutcome(
                                response,
                                expectedReference
                        );
                    }

                } catch (RestClientException unreadableResponse) {
                    return transportError();
                }
            }

            return transportError();

        } catch (RestClientException ex) {

            if (ex.contains(SocketTimeoutException.class)) {
                return new BillerOutcome(
                        BillerOutcome.Kind.TIMEOUT,
                        null,
                        null,
                        null
                );
            }

            return transportError();
        }
    }

    private BillerOutcome mapOutcome(
            PaymentResponse response,
            String expectedReference
    ) {

        if (response == null
                || !expectedReference.equals(response.paymentRef())) {
            return transportError();
        }

        return switch (response.status()) {

            case "CONFIRMED" -> new BillerOutcome(
                    BillerOutcome.Kind.CONFIRMED,
                    response.providerReference(),
                    null,
                    null
            );

            case "FAILED" -> new BillerOutcome(
                    BillerOutcome.Kind.REFUSED,
                    response.providerReference(),
                    response.reasonCode() == null
                            ? "FAILED"
                            : response.reasonCode(),
                    response.reasonMessage() == null
                            ? "ElectroCo refused the payment."
                            : response.reasonMessage()
            );

            case "PENDING" -> new BillerOutcome(
                    BillerOutcome.Kind.PENDING,
                    response.providerReference(),
                    null,
                    null
            );

            default -> transportError();
        };
    }

    private BillerOutcome transportError() {

        return new BillerOutcome(
                BillerOutcome.Kind.TRANSPORT_ERROR,
                null,
                null,
                null
        );
    }

    private record BillResponse(
            String meterId,
            BigInteger amountPiasters,
            String currency
    ) {}

    private record PaymentRequest(
            String paymentRef,
            String meterId,
            BigInteger amountPiasters,
            String currency
    ) {}

    private record PaymentResponse(
            String paymentRef,
            String providerReference,
            String status,
            String reasonCode,
            String reasonMessage
    ) {}
}
