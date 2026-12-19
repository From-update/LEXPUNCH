package com.lexiontech.lexpunch.dto;

import jakarta.validation.constraints.NotBlank;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class SubscriptionDtos {

    public record PlanDto(
        UUID id,
        String code,
        String name,
        String description,
        BigDecimal monthlyPriceInr,
        BigDecimal perActiveEmployeeInr,
        Integer maxEmployees,
        List<String> features,
        boolean custom
    ) {}

    public record CreateSubscriptionRequest(
        @NotBlank String planCode,
        String billingCycle
    ) {}

    public record VerifyPaymentRequest(
        @NotBlank String orderId,
        @NotBlank String paymentId,
        @NotBlank String signature
    ) {}

    public record SubscriptionDto(
        UUID id,
        UUID companyId,
        PlanDto plan,
        String status,
        String billingCycle,
        int activeEmployeeCount,
        BigDecimal quotedAmountInr,
        Instant currentPeriodStart,
        Instant currentPeriodEnd,
        String provider,
        boolean autoRenew,
        String pendingOrderId,
        String razorpayKeyId
    ) {}

    public record PaymentDto(
        UUID id,
        String invoiceNumber,
        BigDecimal amountInr,
        String currency,
        String status,
        String provider,
        String providerOrderId,
        String providerPaymentId,
        String failureReason,
        Instant paidAt,
        Instant createdAt
    ) {}
}
