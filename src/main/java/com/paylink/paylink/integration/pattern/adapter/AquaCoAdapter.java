package com.paylink.paylink.integration.pattern.adapter;

import com.paylink.paylink.integration.ports.BillerBill;
import com.paylink.paylink.integration.ports.BillerInquiry;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;
import org.w3c.dom.Element;
import org.xml.sax.SAXException;
import com.paylink.paylink.integration.ports.BillerOutcome;
import com.paylink.paylink.integration.ports.BillerPayment;
import org.springframework.web.client.RestClientException;

import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;

public class AquaCoAdapter {

    private final RestClient client;

    public AquaCoAdapter(String baseUrl) {
        this.client = RestClient.builder().baseUrl(baseUrl).build();
    }

    public BillerBill inquire(BillerInquiry request) {
        String subscriber = request.fields().get("subscriberNumber");
        if (subscriber == null || subscriber.isBlank()) {
            throw new IllegalArgumentException("subscriberNumber is required");
        }

        String escapedSubscriber = subscriber.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;");

        byte[] body = """
                <WaterBillInquiry>
                    <SubscriberNumber>%s</SubscriberNumber>
                </WaterBillInquiry>
                """.formatted(escapedSubscriber).getBytes(StandardCharsets.UTF_8);

        byte[] response = client.post()
                .uri("/aquaco/soap")
                .contentType(MediaType.TEXT_XML)
                .contentLength(body.length)
                .body(body)
                .retrieve()
                .body(byte[].class);

        if (response == null || response.length == 0) {
            throw new IllegalStateException("INQUIRY_UNAVAILABLE: empty AquaCo response");
        }

        return readBill(response, subscriber);
    }

    public BillerOutcome submitPayment(BillerPayment payment) {
        byte[] body = """
            <WaterPayment>
                <ClientReference>%s</ClientReference>
                <SubscriberNumber>%s</SubscriberNumber>
                <PaidAmount>%s</PaidAmount>
            </WaterPayment>
            """.formatted(
                escapeXml(payment.paymentReference()),
                escapeXml(payment.billerAccountRef()),
                payment.billAmount().toPlainString()
        ).getBytes(StandardCharsets.UTF_8);

        try {
            byte[] response = client.post()
                    .uri("/aquaco/soap")
                    .contentType(MediaType.TEXT_XML)
                    .contentLength(body.length)
                    .body(body)
                    .retrieve()
                    .body(byte[].class);

            if (response == null || response.length == 0) {
                return transportError();
            }

            var factory = DocumentBuilderFactory.newInstance();
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            Element root = factory.newDocumentBuilder()
                    .parse(new ByteArrayInputStream(response))
                    .getDocumentElement();

            if (!"WaterPaymentResult".equals(root.getTagName())
                    || !payment.paymentReference().equals(requiredText(root, "ClientReference"))) {
                return transportError();
            }

            String code = requiredText(root, "ResultCode");
            return switch (code) {
                case "OK" -> new BillerOutcome(
                        BillerOutcome.Kind.CONFIRMED,
                        requiredText(root, "ProviderReference"), null, null
                );
                case "OVERPAYMENT" -> new BillerOutcome(
                        BillerOutcome.Kind.REFUSED,
                        null, code, requiredText(root, "ResultMessage")
                );
                default -> transportError();
            };
        } catch (RestClientException ex) {
            if (ex.contains(java.net.SocketTimeoutException.class)
                    || ex.contains(java.net.http.HttpTimeoutException.class)) {
                return new BillerOutcome(BillerOutcome.Kind.TIMEOUT, null, null, null);
            }
            return transportError();
        } catch (ParserConfigurationException | SAXException | IOException | IllegalStateException ex) {
            return transportError();
        }
    }

    private static String escapeXml(String value) {
        return value.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;");
    }

    private static BillerOutcome transportError() {
        return new BillerOutcome(BillerOutcome.Kind.TRANSPORT_ERROR, null, null, null);
    }

    private BillerBill readBill(byte[] response, String expectedSubscriber) {
        try {
            var factory = DocumentBuilderFactory.newInstance();
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);

            var document = factory.newDocumentBuilder()
                    .parse(new ByteArrayInputStream(response));
            Element root = document.getDocumentElement();

            if (!"WaterBillDetails".equals(root.getTagName())) {
                throw new IllegalStateException("INQUIRY_UNAVAILABLE: unexpected AquaCo response");
            }

            String subscriber = requiredText(root, "SubscriberNumber");
            String currency = requiredText(root, "Currency");
            if (!expectedSubscriber.equals(subscriber) || !"EGP".equals(currency)) {
                throw new IllegalStateException("INQUIRY_UNAVAILABLE: subscriber or currency mismatch");
            }

            BigDecimal amount = new BigDecimal(requiredText(root, "OutstandingAmount"));
            return new BillerBill(subscriber, amount);
        } catch (ParserConfigurationException | SAXException | IOException | NumberFormatException ex) {
            throw new IllegalStateException("INQUIRY_UNAVAILABLE: invalid AquaCo response", ex);
        }
    }

    private String requiredText(Element root, String tag) {
        var nodes = root.getElementsByTagName(tag);
        if (nodes.getLength() != 1 || nodes.item(0).getTextContent().isBlank()) {
            throw new IllegalStateException("INQUIRY_UNAVAILABLE: missing or invalid " + tag);
        }
        return nodes.item(0).getTextContent().strip();
    }
}