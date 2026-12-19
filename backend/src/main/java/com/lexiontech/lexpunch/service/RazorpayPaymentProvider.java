package com.lexiontech.lexpunch.service;

import com.lexiontech.lexpunch.common.BusinessRuleException;
import com.lexiontech.lexpunch.config.AppProperties;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.Map;

@Service
public class RazorpayPaymentProvider implements PaymentProvider {

    private final AppProperties properties;
    private final RestClient restClient;

    public RazorpayPaymentProvider(AppProperties properties) {
        this.properties = properties;
        this.restClient = RestClient.builder()
            .baseUrl("https://api.razorpay.com/v1")
            .build();
    }

    @Override
    public String providerName() {
        return "RAZORPAY";
    }

    @Override
    public boolean isConfigured() {
        var r = properties.razorpay();
        return r.keyId() != null && !r.keyId().isBlank()
            && r.keySecret() != null && !r.keySecret().isBlank();
    }

    @Override
    @SuppressWarnings("unchecked")
    public OrderCreationResult createOrder(String invoiceNumber, BigDecimal amountInr, String currency, String companyName) {
        if (!isConfigured()) {
            throw new BusinessRuleException(
                HttpStatus.SERVICE_UNAVAILABLE,
                "PAYMENT_PROVIDER_UNCONFIGURED",
                "Razorpay credentials (RAZORPAY_KEY_ID / RAZORPAY_KEY_SECRET) are not configured. Integration pending credentials."
            );
        }

        long amountPaise = amountInr.multiply(BigDecimal.valueOf(100)).longValueExact();
        String basicAuth = Base64.getEncoder().encodeToString(
            (properties.razorpay().keyId() + ":" + properties.razorpay().keySecret()).getBytes(StandardCharsets.UTF_8)
        );

        try {
            Map<String, Object> resp = restClient.post()
                .uri("/orders")
                .header(HttpHeaders.AUTHORIZATION, "Basic " + basicAuth)
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of(
                    "amount", amountPaise,
                    "currency", currency,
                    "receipt", invoiceNumber,
                    "notes", Map.of("company", companyName, "product", "LexPunch")
                ))
                .retrieve()
                .body(Map.class);
            if (resp == null || !resp.containsKey("id")) {
                throw new BusinessRuleException(HttpStatus.BAD_GATEWAY, "RAZORPAY_ORDER_FAILED", "Failed to create Razorpay order.");
            }
            return new OrderCreationResult(resp.get("id").toString(), providerName(), amountInr, currency);
        } catch (RestClientException ex) {
            throw new BusinessRuleException(HttpStatus.BAD_GATEWAY, "RAZORPAY_API_ERROR", "Razorpay API error: " + ex.getMessage());
        }
    }

    @Override
    public boolean verifyCheckoutSignature(String orderId, String paymentId, String signature) {
        String secret = properties.razorpay().keySecret();
        if (secret == null || secret.isBlank()) return false;
        String expected = hmacSha256Hex(orderId + "|" + paymentId, secret);
        return MessageDigest.isEqual(
            expected.getBytes(StandardCharsets.UTF_8),
            signature.getBytes(StandardCharsets.UTF_8)
        );
    }

    @Override
    public boolean verifyWebhookSignature(String rawPayload, String signatureHeader) {
        String secret = properties.razorpay().webhookSecret();
        if (secret == null || secret.isBlank() || signatureHeader == null || signatureHeader.isBlank()) {
            return false;
        }
        String expected = hmacSha256Hex(rawPayload, secret);
        return MessageDigest.isEqual(
            expected.getBytes(StandardCharsets.UTF_8),
            signatureHeader.getBytes(StandardCharsets.UTF_8)
        );
    }

    public static String hmacSha256Hex(String payload, String secret) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] raw = mac.doFinal(payload.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(raw.length * 2);
            for (byte b : raw) sb.append(String.format("%02x", b));
            return sb.toString();
        } catch (Exception ex) {
            throw new IllegalStateException("HMAC-SHA256 failure", ex);
        }
    }
}
