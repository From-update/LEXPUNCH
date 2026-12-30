package com.lexiontech.lexpunch.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.lexiontech.lexpunch.common.BusinessRuleException;
import com.lexiontech.lexpunch.common.PageResponse;
import com.lexiontech.lexpunch.common.ResourceNotFoundException;
import com.lexiontech.lexpunch.config.AppProperties;
import com.lexiontech.lexpunch.domain.*;
import com.lexiontech.lexpunch.dto.SubscriptionDtos.*;
import com.lexiontech.lexpunch.repository.*;
import com.lexiontech.lexpunch.security.TenantGuard;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;

@Service
public class SubscriptionBillingService {

    private static final Logger log = LoggerFactory.getLogger(SubscriptionBillingService.class);

    private final SubscriptionPlanRepository planRepository;
    private final SubscriptionRepository subscriptionRepository;
    private final PaymentRepository paymentRepository;
    private final CompanyRepository companyRepository;
    private final EmployeeRepository employeeRepository;
    private final PaymentProvider paymentProvider;
    private final AppProperties appProperties;
    private final TenantGuard tenantGuard;
    private final AuditService auditService;
    private final ObjectMapper objectMapper;

    public SubscriptionBillingService(
        SubscriptionPlanRepository planRepository,
        SubscriptionRepository subscriptionRepository,
        PaymentRepository paymentRepository,
        CompanyRepository companyRepository,
        EmployeeRepository employeeRepository,
        PaymentProvider paymentProvider,
        AppProperties appProperties,
        TenantGuard tenantGuard,
        AuditService auditService,
        ObjectMapper objectMapper
    ) {
        this.planRepository = planRepository;
        this.subscriptionRepository = subscriptionRepository;
        this.paymentRepository = paymentRepository;
        this.companyRepository = companyRepository;
        this.employeeRepository = employeeRepository;
        this.paymentProvider = paymentProvider;
        this.appProperties = appProperties;
        this.tenantGuard = tenantGuard;
        this.auditService = auditService;
        this.objectMapper = objectMapper;
    }

    @Transactional(readOnly = true)
    public List<PlanDto> listPlans() {
        return planRepository.findByActiveTrueOrderByMonthlyPriceInrAsc().stream().map(this::toPlanDto).toList();
    }

    @Transactional(readOnly = true)
    public SubscriptionDto getCurrentSubscription() {
        UUID companyId = tenantGuard.requireCompanyId();
        SubscriptionEntity sub = subscriptionRepository.findTopByCompanyIdOrderByCreatedAtDesc(companyId)
            .orElseThrow(() -> new ResourceNotFoundException("No subscription found for company."));
        SubscriptionPlanEntity plan = planRepository.findById(sub.getPlanId())
            .orElseThrow(() -> new ResourceNotFoundException("Subscription plan not found."));
        int activeCount = (int) employeeRepository.countByCompanyIdAndStatusAndDeletedAtIsNull(companyId, "ACTIVE");
        return toSubscriptionDto(sub, plan, activeCount, null);
    }

    @Transactional
    public SubscriptionDto initiateSubscription(CreateSubscriptionRequest req) {
        UUID companyId = tenantGuard.requireCompanyId();
        CompanyEntity company = companyRepository.findByIdAndDeletedAtIsNull(companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Company not found."));
        SubscriptionPlanEntity plan = planRepository.findByCodeIgnoreCase(req.planCode().trim())
            .orElseThrow(() -> new ResourceNotFoundException("Subscription plan not found: " + req.planCode()));

        int activeCount = (int) employeeRepository.countByCompanyIdAndStatusAndDeletedAtIsNull(companyId, "ACTIVE");
        if (plan.getMaxEmployees() != null && activeCount > plan.getMaxEmployees()) {
            throw new BusinessRuleException("PLAN_CAPACITY_EXCEEDED",
                "Cannot downgrade to " + plan.getName() + " (max " + plan.getMaxEmployees() + " employees) while having " + activeCount + " active employees.");
        }
        if (plan.isCustom() || plan.getMonthlyPriceInr() == null) {
            throw new BusinessRuleException("CUSTOM_PLAN_CONTACT_SALES",
                "Enterprise custom pricing requires an account quote from LexionTech Solution.");
        }

        // Compute monthly amount: plan base monthly price (or per-active-employee if exceeding base, capped at plan rules)
        BigDecimal amount = plan.getMonthlyPriceInr();
        String invoiceNo = "LEX-" + System.currentTimeMillis() + "-" + companyId.toString().substring(0, 6).toUpperCase();

        PaymentProvider.OrderCreationResult order = paymentProvider.createOrder(invoiceNo, amount, "INR", company.getName());

        SubscriptionEntity sub = new SubscriptionEntity();
        sub.setCompanyId(companyId);
        sub.setPlanId(plan.getId());
        sub.setStatus("PENDING_PAYMENT");
        sub.setBillingCycle(req.billingCycle() != null ? req.billingCycle().toUpperCase() : "MONTHLY");
        sub.setActiveEmployeeCount(activeCount);
        sub.setQuotedAmountInr(amount);
        sub.setProvider(paymentProvider.providerName());
        sub = subscriptionRepository.save(sub);

        PaymentEntity payment = new PaymentEntity();
        payment.setCompanyId(companyId);
        payment.setSubscriptionId(sub.getId());
        payment.setProvider(paymentProvider.providerName());
        payment.setProviderOrderId(order.orderId());
        payment.setInvoiceNumber(invoiceNo);
        payment.setAmountInr(amount);
        payment.setCurrency("INR");
        payment.setStatus("PENDING");
        paymentRepository.save(payment);

        auditService.record(companyId, "SUBSCRIPTION_ORDER_CREATED", "SUBSCRIPTION", sub.getId(), null,
            Map.of("planCode", plan.getCode(), "orderId", order.orderId(), "amountInr", amount), null);

        return toSubscriptionDto(sub, plan, activeCount, order.orderId());
    }

    @Transactional
    public SubscriptionDto confirmCheckoutPayment(VerifyPaymentRequest req) {
        UUID companyId = tenantGuard.requireCompanyId();
        PaymentEntity payment = paymentRepository.findByProviderOrderId(req.orderId())
            .orElseThrow(() -> new ResourceNotFoundException("Payment order not found."));
        if (!companyId.equals(payment.getCompanyId())) {
            throw new BusinessRuleException(HttpStatus.FORBIDDEN, "FORBIDDEN", "Order belongs to another company.");
        }
        if (!paymentProvider.verifyCheckoutSignature(req.orderId(), req.paymentId(), req.signature())) {
            payment.setStatus("FAILED");
            payment.setFailureReason("Invalid checkout signature");
            paymentRepository.save(payment);
            throw new BusinessRuleException(HttpStatus.BAD_REQUEST, "INVALID_PAYMENT_SIGNATURE", "Payment signature verification failed.");
        }

        activatePaidPayment(payment, req.paymentId(), req.signature(), Map.of("source", "checkout_verify"));
        SubscriptionEntity sub = subscriptionRepository.findById(payment.getSubscriptionId()).orElseThrow();
        SubscriptionPlanEntity plan = planRepository.findById(sub.getPlanId()).orElseThrow();
        int activeCount = (int) employeeRepository.countByCompanyIdAndStatusAndDeletedAtIsNull(companyId, "ACTIVE");
        return toSubscriptionDto(sub, plan, activeCount, null);
    }

    @Transactional
    public void handleRazorpayWebhook(String rawBody, String signatureHeader) {
        if (!paymentProvider.verifyWebhookSignature(rawBody, signatureHeader)) {
            throw new BusinessRuleException(HttpStatus.UNAUTHORIZED, "INVALID_WEBHOOK_SIGNATURE", "Webhook signature verification failed.");
        }
        try {
            Map<String, Object> payload = objectMapper.readValue(rawBody, new TypeReference<>() {});
            String event = String.valueOf(payload.get("event"));
            Map<String, Object> entity = extractPaymentEntity(payload);
            String orderId = entity != null ? Objects.toString(entity.get("order_id"), null) : null;
            String paymentId = entity != null ? Objects.toString(entity.get("id"), null) : null;
            if (orderId == null) return;

            Optional<PaymentEntity> opt = paymentRepository.findByProviderOrderId(orderId);
            if (opt.isEmpty()) return;
            PaymentEntity payment = opt.get();

            if ("payment.captured".equals(event) || "order.paid".equals(event)) {
                activatePaidPayment(payment, paymentId, signatureHeader, payload);
            } else if ("payment.failed".equals(event)) {
                payment.setStatus("FAILED");
                payment.setFailureReason(entity != null ? Objects.toString(entity.get("error_description"), "Payment failed") : "Payment failed");
                payment.setRawWebhookPayload(payload);
                paymentRepository.save(payment);

                subscriptionRepository.findById(payment.getSubscriptionId()).ifPresent(sub -> {
                    sub.setStatus("PAST_DUE");
                    subscriptionRepository.save(sub);
                });
            }
        } catch (BusinessRuleException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new BusinessRuleException(HttpStatus.BAD_REQUEST, "INVALID_WEBHOOK_PAYLOAD", "Malformed webhook JSON");
        }
    }

    @Transactional(readOnly = true)
    public PageResponse<PaymentDto> listPayments(Pageable pageable) {
        UUID companyId = tenantGuard.requireCompanyId();
        return PageResponse.from(paymentRepository.findByCompanyIdOrderByCreatedAtDesc(companyId, pageable)
            .map(p -> new PaymentDto(
                p.getId(), p.getInvoiceNumber(), p.getAmountInr(), p.getCurrency(),
                p.getStatus(), p.getProvider(), p.getProviderOrderId(), p.getProviderPaymentId(),
                p.getFailureReason(), p.getPaidAt(), p.getCreatedAt()
            )));
    }

    @Scheduled(cron = "0 0 2 * * *")
    @Transactional
    public void processExpiredSubscriptions() {
        Instant now = Instant.now();
        for (SubscriptionEntity sub : subscriptionRepository.findByStatusAndCurrentPeriodEndBefore("ACTIVE", now)) {
            sub.setStatus("EXPIRED");
            subscriptionRepository.save(sub);
            log.info("Marked expired subscription {} for company {}", sub.getId(), sub.getCompanyId());
        }
        for (SubscriptionEntity trial : subscriptionRepository.findByStatusAndCurrentPeriodEndBefore("TRIAL", now)) {
            trial.setStatus("EXPIRED");
            subscriptionRepository.save(trial);
        }
    }

    private void activatePaidPayment(PaymentEntity payment, String paymentId, String signature, Map<String, Object> rawPayload) {
        if ("PAID".equals(payment.getStatus())) {
            return; // Idempotent webhook handling
        }
        Instant now = Instant.now();
        payment.setStatus("PAID");
        payment.setProviderPaymentId(paymentId);
        payment.setProviderSignature(signature);
        payment.setPaidAt(now);
        payment.setRawWebhookPayload(rawPayload);
        paymentRepository.save(payment);

        SubscriptionEntity sub = subscriptionRepository.findById(payment.getSubscriptionId()).orElseThrow();
        sub.setStatus("ACTIVE");
        sub.setCurrentPeriodStart(now);
        sub.setCurrentPeriodEnd(now.plus(30, ChronoUnit.DAYS));
        subscriptionRepository.save(sub);

        auditService.record(payment.getCompanyId(), "PAYMENT_CONFIRMED", "PAYMENT", payment.getId(),
            null, Map.of("invoiceNumber", payment.getInvoiceNumber(), "paymentId", String.valueOf(paymentId)),
            "Subscription activated after verified payment");
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> extractPaymentEntity(Map<String, Object> payload) {
        Object p = payload.get("payload");
        if (p instanceof Map<?, ?> pm) {
            Object pay = pm.get("payment");
            if (pay instanceof Map<?, ?> payMap) {
                Object ent = payMap.get("entity");
                if (ent instanceof Map<?, ?> entMap) {
                    return (Map<String, Object>) entMap;
                }
            }
        }
        return null;
    }

    private PlanDto toPlanDto(SubscriptionPlanEntity p) {
        return toPlanDto(p, p.getMaxEmployees());
    }

    private PlanDto toPlanDto(SubscriptionPlanEntity p, Integer effectiveMaxEmployees) {
        return new PlanDto(p.getId(), p.getCode(), p.getName(), p.getDescription(),
            p.getMonthlyPriceInr(), p.getPerActiveEmployeeInr(), effectiveMaxEmployees, p.getFeatures(), p.isCustom());
    }

    private SubscriptionDto toSubscriptionDto(SubscriptionEntity sub, SubscriptionPlanEntity plan, int activeCount, String pendingOrderId) {
        Integer effectiveMax = companyRepository.findByIdAndDeletedAtIsNull(sub.getCompanyId())
            .map(CompanyEntity::getMaxEmployeesOverride)
            .orElse(plan.getMaxEmployees());
        return new SubscriptionDto(
            sub.getId(), sub.getCompanyId(), toPlanDto(plan, effectiveMax), sub.getStatus(), sub.getBillingCycle(),
            activeCount, sub.getQuotedAmountInr(), sub.getCurrentPeriodStart(), sub.getCurrentPeriodEnd(),
            sub.getProvider(), sub.isAutoRenew(), pendingOrderId, appProperties.razorpay().keyId()
        );
    }
}
