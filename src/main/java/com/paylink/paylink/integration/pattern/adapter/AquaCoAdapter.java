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
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.w3c.dom.Element;
import org.xml.sax.SAXException;

import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.net.SocketTimeoutException;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;

@Component
public class AquaCoAdapter implements BillerAdapter {

    private static final int TIMEOUT_MS = 10_000;

    private final RestClient client;

    public AquaCoAdapter(
            @Value("${paylink.billers.aquaco.base-url:${AQUACO_BASE_URL:http://localhost:8082}}") String baseUrl
    ) {
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(TIMEOUT_MS);
        factory.setReadTimeout(TIMEOUT_MS);
        this.client = RestClient.builder().requestFactory(factory).baseUrl(baseUrl).build();
    }

    @Override
    public String billerCode() {
        return "AQUA_CO";
    }

    @Override
    public BillerBill inquire(BillerInquiry request) {
        String subscriber = request.fields().get("subscriptionNumber");
        if (subscriber == null || subscriber.isBlank()) {
            subscriber = request.fields().get("subscriberNumber");
        }
        if (subscriber == null || subscriber.isBlank()) {
            throw new IllegalArgumentException("subscriptionNumber or subscriberNumber is required");
        }

        String xml = """
                <WaterBillInquiry>
                    <SubscriberNumber>%s</SubscriberNumber>
                </WaterBillInquiry>
                """.formatted(escapeXml(subscriber));

        try {
            Element root = postXml(xml);
            if (!"WaterBillDetails".equals(root.getTagName())) {
                throw new IllegalStateException("INQUIRY_UNAVAILABLE: unexpected AquaCo response");
            }

            String returnedSubscriber = requiredText(root, "SubscriberNumber");
            String currency = requiredText(root, "Currency");
            if (!subscriber.equals(returnedSubscriber) || !"EGP".equals(currency)) {
                throw new IllegalStateException("INQUIRY_UNAVAILABLE: subscriber or currency mismatch");
            }

            BigDecimal amount = new BigDecimal(requiredText(root, "OutstandingAmount"));
            return new BillerBill(returnedSubscriber, amount);
        } catch (RestClientException | IOException | SAXException
                 | ParserConfigurationException | IllegalArgumentException ex) {
            throw new IllegalStateException("INQUIRY_UNAVAILABLE", ex);
        }
    }

    @Override
    public BillerOutcome submitPayment(BillerPayment payment) {
        String xml = """
                <WaterPayment>
                    <ClientReference>%s</ClientReference>
                    <SubscriberNumber>%s</SubscriberNumber>
                    <PaidAmount>%s</PaidAmount>
                </WaterPayment>
                """.formatted(
                escapeXml(payment.paymentReference()),
                escapeXml(payment.billerAccountRef()),
                payment.billAmount().toPlainString()
        );

        return requestPaymentOutcome(xml, payment.paymentReference());
    }

    @Override
    public BillerOutcome queryStatus(String paymentReference) {
        String xml = """
                <WaterPaymentStatus>
                    <ClientReference>%s</ClientReference>
                </WaterPaymentStatus>
                """.formatted(escapeXml(paymentReference));

        return requestPaymentOutcome(xml, paymentReference);
    }

    private BillerOutcome requestPaymentOutcome(String xml, String expectedReference) {
        try {
            Element root = postXml(xml);

            if (!"WaterPaymentResult".equals(root.getTagName())
                    || !expectedReference.equals(requiredText(root, "ClientReference"))) {
                return transportError();
            }

            String code = requiredText(root, "ResultCode");
            return switch (code) {
                case "OK" -> new BillerOutcome(
                        BillerOutcome.Kind.CONFIRMED,
                        requiredText(root, "ProviderReference"),
                        null,
                        null
                );
                case "OVERPAYMENT" -> new BillerOutcome(
                        BillerOutcome.Kind.REFUSED,
                        null,
                        code,
                        requiredText(root, "ResultMessage")
                );
                default -> transportError();
            };
        } catch (RestClientException ex) {
            if (ex.contains(SocketTimeoutException.class) || ex.contains(HttpTimeoutException.class)) {
                return new BillerOutcome(BillerOutcome.Kind.TIMEOUT, null, null, null);
            }
            return transportError();
        } catch (IOException | SAXException | ParserConfigurationException | IllegalArgumentException ex) {
            return transportError();
        }
    }

    private Element postXml(String xml)
            throws IOException, SAXException, ParserConfigurationException {
        byte[] body = xml.getBytes(StandardCharsets.UTF_8);

        byte[] response = client.post()
                .uri("/aquaco/soap")
                .contentType(MediaType.TEXT_XML)
                .contentLength(body.length)
                .body(body)
                .retrieve()
                .body(byte[].class);

        if (response == null || response.length == 0) {
            throw new IOException("Empty AquaCo response");
        }

        var factory = DocumentBuilderFactory.newInstance();
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);

        return factory.newDocumentBuilder()
                .parse(new ByteArrayInputStream(response))
                .getDocumentElement();
    }

    private static String requiredText(Element root, String tag) {
        var nodes = root.getElementsByTagName(tag);
        if (nodes.getLength() != 1) {
            throw new IllegalArgumentException("Missing or repeated AquaCo field: " + tag);
        }

        String value = nodes.item(0).getTextContent().strip();
        if (value.isEmpty()) {
            throw new IllegalArgumentException("Empty AquaCo field: " + tag);
        }
        return value;
    }

    private static String escapeXml(String value) {
        return value.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;");
    }

    private static BillerOutcome transportError() {
        return new BillerOutcome(BillerOutcome.Kind.TRANSPORT_ERROR, null, null, null);
    }
}