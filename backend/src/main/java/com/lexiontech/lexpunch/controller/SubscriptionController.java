package com.lexiontech.lexpunch.controller;

import com.lexiontech.lexpunch.common.ApiResponse;
import com.lexiontech.lexpunch.common.PageResponse;
import com.lexiontech.lexpunch.dto.SubscriptionDtos.*;
import com.lexiontech.lexpunch.service.SubscriptionBillingService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "Subscriptions & Billing", description = "SaaS plans, Razorpay orders, payment confirmation, and signed webhooks")
public class SubscriptionController {

    private final SubscriptionBillingService billingService;

    public SubscriptionController(SubscriptionBillingService billingService) {
        this.billingService = billingService;
    }

    @GetMapping("/subscriptions/plans")
    public ApiResponse<List<PlanDto>> listPlans() {
        return ApiResponse.ok(billingService.listPlans());
    }

    @PostMapping("/subscriptions")
    @PreAuthorize("hasAuthority('PERM_SUBSCRIPTION_MANAGE')")
    public ApiResponse<SubscriptionDto> createSubscription(@Valid @RequestBody CreateSubscriptionRequest req) {
        return ApiResponse.ok("Subscription checkout order created", billingService.initiateSubscription(req));
    }

    @GetMapping("/subscriptions/current")
    @PreAuthorize("hasAuthority('PERM_SUBSCRIPTION_MANAGE')")
    public ApiResponse<SubscriptionDto> currentSubscription() {
        return ApiResponse.ok(billingService.getCurrentSubscription());
    }

    @PostMapping("/subscriptions/verify-payment")
    @PreAuthorize("hasAuthority('PERM_SUBSCRIPTION_MANAGE')")
    public ApiResponse<SubscriptionDto> verifyPayment(@Valid @RequestBody VerifyPaymentRequest req) {
        return ApiResponse.ok("Payment confirmed and subscription activated", billingService.confirmCheckoutPayment(req));
    }

    @GetMapping("/subscriptions/payments")
    @PreAuthorize("hasAuthority('PERM_SUBSCRIPTION_MANAGE')")
    public ApiResponse<PageResponse<PaymentDto>> paymentHistory(
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "20") int size
    ) {
        return ApiResponse.ok(billingService.listPayments(PageRequest.of(page, size)));
    }

    @PostMapping("/payments/webhook/razorpay")
    public ApiResponse<Void> razorpayWebhook(
        @RequestBody String rawPayload,
        @RequestHeader(value = "X-Razorpay-Signature", required = false) String signature
    ) {
        billingService.handleRazorpayWebhook(rawPayload, signature);
        return ApiResponse.ok("Webhook processed", null);
    }
}
