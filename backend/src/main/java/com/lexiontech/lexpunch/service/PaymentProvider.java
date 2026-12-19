package com.lexiontech.lexpunch.service;

import java.math.BigDecimal;

public interface PaymentProvider {
    record OrderCreationResult(String orderId, String providerName, BigDecimal amountInr, String currency) {}

    String providerName();
    boolean isConfigured();
    OrderCreationResult createOrder(String invoiceNumber, BigDecimal amountInr, String currency, String companyName);
    boolean verifyCheckoutSignature(String orderId, String paymentId, String signature);
    boolean verifyWebhookSignature(String rawPayload, String signatureHeader);
}
