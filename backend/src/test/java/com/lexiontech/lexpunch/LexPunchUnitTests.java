package com.lexiontech.lexpunch;

import com.lexiontech.lexpunch.common.AesGcmCryptoService;
import com.lexiontech.lexpunch.common.TenantAccessDeniedException;
import com.lexiontech.lexpunch.config.AppProperties;
import com.lexiontech.lexpunch.security.JwtService;
import com.lexiontech.lexpunch.security.TenantContext;
import com.lexiontech.lexpunch.security.TenantGuard;
import com.lexiontech.lexpunch.service.RazorpayPaymentProvider;
import com.lexiontech.lexpunch.service.ShiftGeofenceService;
import io.jsonwebtoken.Claims;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class LexPunchUnitTests {

    private AppProperties testProps() {
        return new AppProperties(
            new AppProperties.Cors(List.of("http://localhost:5173")),
            new AppProperties.Jwt("test-jwt-secret-key-must-be-at-least-32-bytes-long", 900, 86400),
            new AppProperties.Biometric("MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=", 5, 15),
            new AppProperties.FaceService("http://localhost:8000", "tok", 10),
            new AppProperties.Storage("local", "./storage", "", "ap-south-1"),
            new AppProperties.Razorpay("rzp_test_key", "rzp_test_secret", "wh_test_secret"),
            new AppProperties.Firebase(false, ""),
            new AppProperties.RateLimit(false, 100),
            new AppProperties.Bootstrap("", "")
        );
    }

    @AfterEach
    void cleanContext() {
        TenantContext.clear();
    }

    @Test
    void aesGcmEncryptDecryptRoundTripWithUniqueIv() {
        AesGcmCryptoService crypto = new AesGcmCryptoService(testProps());
        byte[] sample = "embedding-vector-128d-sample-bytes".getBytes(StandardCharsets.UTF_8);

        var enc1 = crypto.encrypt(sample);
        var enc2 = crypto.encrypt(sample);

        assertFalse(java.util.Arrays.equals(enc1.iv(), enc2.iv()), "Each encryption must generate a fresh random IV");
        assertArrayEquals(sample, crypto.decrypt(enc1.ciphertext(), enc1.iv()));
        assertArrayEquals(sample, crypto.decrypt(enc2.ciphertext(), enc2.iv()));
    }

    @Test
    void jwtTokenContainsTenantAndPermissions() {
        JwtService jwt = new JwtService(testProps());
        UUID userId = UUID.randomUUID();
        UUID companyId = UUID.randomUUID();
        UUID empId = UUID.randomUUID();

        String token = jwt.generateAccessToken(
            userId, companyId, empId, "emp@acme.in", false,
            Set.of("EMPLOYEE"), Set.of("ATTENDANCE_PUNCH", "LEAVE_APPLY")
        );

        Claims claims = jwt.parseAndValidate(token);
        assertEquals(userId.toString(), claims.getSubject());
        assertEquals(companyId.toString(), claims.get("companyId", String.class));
        assertEquals(empId.toString(), claims.get("employeeId", String.class));
        assertFalse(Boolean.TRUE.equals(claims.get("platformAdmin", Boolean.class)));
    }

    @Test
    void tenantGuardBlocksCrossCompanyAccess() {
        UUID companyA = UUID.randomUUID();
        UUID companyB = UUID.randomUUID();
        TenantContext.set(new TenantContext.ContextData(
            UUID.randomUUID(), companyA, null, false, Set.of("COMPANY_ADMIN"), Set.of()
        ));

        TenantGuard guard = new TenantGuard();
        assertEquals(companyA, guard.resolveScopedCompanyId(null));
        assertEquals(companyA, guard.resolveScopedCompanyId(companyA));
        assertThrows(TenantAccessDeniedException.class, () -> guard.resolveScopedCompanyId(companyB));
        assertThrows(TenantAccessDeniedException.class, () -> guard.assertEntityTenant(companyB));
    }

    @Test
    void haversineDistanceAccurateForOfficeGeofence() {
        // Two points ~111m apart in Bengaluru (0.001 deg latitude ~ 111.2m)
        double d = ShiftGeofenceService.haversineMeters(12.9716, 77.5946, 12.9726, 77.5946);
        assertTrue(d > 105.0 && d < 120.0, "Expected ~111m, got " + d);
        assertEquals(0.0, ShiftGeofenceService.haversineMeters(12.9716, 77.5946, 12.9716, 77.5946), 0.01);
    }

    @Test
    void razorpaySignatureAndWebhookVerificationRejectsTampering() {
        RazorpayPaymentProvider provider = new RazorpayPaymentProvider(testProps());
        String orderId = "order_P9x123";
        String paymentId = "pay_Q8y456";
        String validCheckoutSig = RazorpayPaymentProvider.hmacSha256Hex(orderId + "|" + paymentId, "rzp_test_secret");

        assertTrue(provider.verifyCheckoutSignature(orderId, paymentId, validCheckoutSig));
        assertFalse(provider.verifyCheckoutSignature(orderId, paymentId, "tampered_sig"));

        String webhookBody = "{\"event\":\"payment.captured\"}";
        String validWebhookSig = RazorpayPaymentProvider.hmacSha256Hex(webhookBody, "wh_test_secret");
        assertTrue(provider.verifyWebhookSignature(webhookBody, validWebhookSig));
        assertFalse(provider.verifyWebhookSignature(webhookBody + " ", validWebhookSig));
    }
}
