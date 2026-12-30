package com.lexiontech.lexpunch;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.lexiontech.lexpunch.domain.AttendanceEntity;
import com.lexiontech.lexpunch.dto.BiometricDtos.*;
import com.lexiontech.lexpunch.repository.AttendanceRepository;
import com.lexiontech.lexpunch.service.FaceServiceClient;
import com.lexiontech.lexpunch.service.RazorpayPaymentProvider;
import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.Path;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.ByteBuffer;
import java.nio.FloatBuffer;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.*;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class LexPunchIntegrationTests {

    private static EmbeddedPostgres embeddedPostgres;

    @TempDir
    static Path tempMediaDir;

    @DynamicPropertySource
    static void postgresProperties(DynamicPropertyRegistry registry) throws Exception {
        if (embeddedPostgres == null) {
            embeddedPostgres = EmbeddedPostgres.builder().start();
        }
        registry.add("spring.datasource.url", () -> embeddedPostgres.getJdbcUrl("postgres", "postgres"));
        registry.add("spring.datasource.username", () -> "postgres");
        registry.add("spring.datasource.password", () -> "postgres");
        registry.add("lexpunch.storage.media-path", () -> tempMediaDir.toString());
        registry.add("lexpunch.bootstrap.super-admin-email", () -> "superadmin@lexpunch.in");
        registry.add("lexpunch.bootstrap.super-admin-password", () -> "SuperAdmin@2026!");
        registry.add("lexpunch.razorpay.key-id", () -> "rzp_test_123");
        registry.add("lexpunch.razorpay.key-secret", () -> "rzp_secret_123");
        registry.add("lexpunch.razorpay.webhook-secret", () -> "wh_secret_123");
        registry.add("lexpunch.rate-limit.enabled", () -> "false");
    }

    @AfterAll
    static void stopDb() throws Exception {
        if (embeddedPostgres != null) {
            embeddedPostgres.close();
        }
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private AttendanceRepository attendanceRepository;

    @MockitoBean
    private FaceServiceClient faceServiceClient;

    private String validTemplateB64;

    @BeforeEach
    void setupFaceMocks() {
        byte[] vecBytes = new byte[128 * 4];
        FloatBuffer fb = ByteBuffer.wrap(vecBytes).asFloatBuffer();
        for (int i = 0; i < 128; i++) fb.put(i == 0 ? 1.0f : 0.0f);
        validTemplateB64 = Base64.getEncoder().encodeToString(vecBytes);

        var okQuality = new FaceServiceQuality(1, 0.98, 160, 160, 120.0, 130.0, 45.0, 0.95, true, List.of(), 0.28, 0.20, 0.44, 0.56);
        var okLiveness = new FaceServiceLiveness(true, 0.92, "ACTIVE_MULTIFRAME_MOTION_AND_PHOTOMETRIC", false, 3, List.of());

        String tinyWebpB64 = Base64.getEncoder().encodeToString("RIFF\u0000\u0000\u0000\u0000WEBPVP8 ".getBytes());

        when(faceServiceClient.enroll(anyList(), anyBoolean(), any(), nullable(Double.class)))
            .thenReturn(new FaceServiceEnrollResponse(
                true, "OPENCV_ONNX_SFACE", "yunet-2023mar/sface-2021dec",
                validTemplateB64, 128, okQuality, okLiveness, null, "Enrolled",
                tinyWebpB64, "webp"
            ));

        when(faceServiceClient.verify(anyList(), anyString(), anyDouble(), anyBoolean(), any(), any(), nullable(Double.class)))
            .thenReturn(new FaceServiceVerifyResponse(
                "VERIFIED", true, 0.94, 0.89, 0.65, "OPENCV_ONNX_SFACE",
                "yunet-2023mar/sface-2021dec", okQuality, okLiveness, null, "Verified",
                tinyWebpB64, "webp"
            ));

        when(faceServiceClient.checkQuality(anyList(), nullable(String.class), nullable(Double.class)))
            .thenReturn(new FaceServiceQualityResponse("OPENCV_ONNX_SFACE", okQuality, okLiveness));
    }

    private String loginAndGetToken(String email, String password) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("email", email, "password", password))))
            .andExpect(status().isOk())
            .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).path("data").path("accessToken").asText();
    }

    @Test
    void fullMultiTenantSecurityBiometricsAttendanceLeaveBillingAndExportFlow() throws Exception {
        // 1. Login as bootstrapped SUPER_ADMIN
        String superToken = loginAndGetToken("superadmin@lexpunch.in", "SuperAdmin@2026!");

        // 2. Create Company Alpha and Company Beta
        MvcResult compARes = mockMvc.perform(post("/api/v1/companies")
                .header("Authorization", "Bearer " + superToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "name", "Alpha Tech Pvt Ltd",
                    "slug", "alpha-tech",
                    "email", "ops@alphatech.in",
                    "timezone", "Asia/Kolkata",
                    "adminFullName", "Alpha Admin",
                    "adminEmail", "admin@alphatech.in",
                    "adminPassword", "Alpha@2026!"
                ))))
            .andExpect(status().isOk())
            .andReturn();
        String companyAId = objectMapper.readTree(compARes.getResponse().getContentAsString()).path("data").path("id").asText();

        MvcResult compBRes = mockMvc.perform(post("/api/v1/companies")
                .header("Authorization", "Bearer " + superToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "name", "Beta Corp",
                    "slug", "beta-corp",
                    "email", "ops@betacorp.in",
                    "timezone", "Asia/Kolkata",
                    "adminFullName", "Beta Admin",
                    "adminEmail", "admin@betacorp.in",
                    "adminPassword", "Beta@2026!"
                ))))
            .andExpect(status().isOk())
            .andReturn();
        String companyBId = objectMapper.readTree(compBRes.getResponse().getContentAsString()).path("data").path("id").asText();

        String alphaAdminToken = loginAndGetToken("admin@alphatech.in", "Alpha@2026!");
        String betaAdminToken = loginAndGetToken("admin@betacorp.in", "Beta@2026!");

        // 3. Cross-tenant isolation: Alpha admin CANNOT read Beta company or call SUPER_ADMIN list
        mockMvc.perform(get("/api/v1/companies/" + companyBId)
                .header("Authorization", "Bearer " + alphaAdminToken))
            .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/companies")
                .header("Authorization", "Bearer " + alphaAdminToken))
            .andExpect(status().isForbidden());

        // 4. Alpha Admin creates a branch, geofence, and employee
        MvcResult branchRes = mockMvc.perform(post("/api/v1/branches")
                .header("Authorization", "Bearer " + alphaAdminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "name", "Bengaluru Hub", "code", "BLR-01", "city", "Bengaluru", "country", "India",
                    "latitude", 12.9716, "longitude", 77.5946, "headquarters", false, "active", true
                ))))
            .andExpect(status().isOk())
            .andReturn();
        String branchId = objectMapper.readTree(branchRes.getResponse().getContentAsString()).path("data").path("id").asText();

        mockMvc.perform(post("/api/v1/geofences")
                .header("Authorization", "Bearer " + alphaAdminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "branchId", branchId, "name", "BLR Office Perimeter",
                    "latitude", 12.9716, "longitude", 77.5946, "radiusMeters", 150,
                    "maxAccuracyMeters", 100, "strictEnforcement", true, "allowExceptionRequest", true, "active", true
                ))))
            .andExpect(status().isOk());

        MvcResult empRes = mockMvc.perform(post("/api/v1/employees")
                .header("Authorization", "Bearer " + alphaAdminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "employeeCode", "ALP-101", "firstName", "Riya", "lastName", "Sharma",
                    "workEmail", "riya@alphatech.in", "initialPassword", "Riya@2026!",
                    "joiningDate", LocalDate.now().toString(), "branchId", branchId, "roleName", "EMPLOYEE"
                ))))
            .andExpect(status().isOk())
            .andReturn();
        String empId = objectMapper.readTree(empRes.getResponse().getContentAsString()).path("data").path("id").asText();

        // List employees with null optional filters & with search query (verifies PostgreSQL predicate safety)
        mockMvc.perform(get("/api/v1/employees?page=0&size=50")
                .header("Authorization", "Bearer " + alphaAdminToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.items[0].employeeCode").value("ALP-101"));

        mockMvc.perform(get("/api/v1/employees?search=riya&page=0&size=20")
                .header("Authorization", "Bearer " + alphaAdminToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.items", hasSize(1)));

        mockMvc.perform(get("/api/v1/attendance/history?page=0&size=40")
                .header("Authorization", "Bearer " + alphaAdminToken))
            .andExpect(status().isOk());

        // Update employee keeping same role (regression test for uq_user_roles_user_role) then changing and restoring role
        mockMvc.perform(put("/api/v1/employees/" + empId)
                .header("Authorization", "Bearer " + alphaAdminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "firstName", "Riya", "lastName", "Sharma", "phone", "9876543210",
                    "designation", "Senior Engineer", "employmentType", "FULL_TIME",
                    "branchId", branchId, "status", "ACTIVE", "roleName", "EMPLOYEE",
                    "manualAttendanceAllowed", false
                ))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.designation").value("Senior Engineer"))
            .andExpect(jsonPath("$.data.roleName").value("EMPLOYEE"));

        mockMvc.perform(put("/api/v1/employees/" + empId)
                .header("Authorization", "Bearer " + alphaAdminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "firstName", "Riya", "lastName", "Sharma", "designation", "Team Lead",
                    "employmentType", "FULL_TIME", "branchId", branchId, "status", "ACTIVE",
                    "roleName", "DEPARTMENT_MANAGER", "manualAttendanceAllowed", false
                ))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.roleName").value("DEPARTMENT_MANAGER"));

        mockMvc.perform(put("/api/v1/employees/" + empId)
                .header("Authorization", "Bearer " + alphaAdminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "firstName", "Riya", "lastName", "Sharma", "designation", "Senior Engineer",
                    "employmentType", "FULL_TIME", "branchId", branchId, "status", "ACTIVE",
                    "roleName", "EMPLOYEE", "manualAttendanceAllowed", false
                ))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.roleName").value("EMPLOYEE"));

        // Cross-tenant check: Beta Admin CANNOT view Alpha Employee
        mockMvc.perform(get("/api/v1/employees/" + empId)
                .header("Authorization", "Bearer " + betaAdminToken))
            .andExpect(status().isNotFound());

        // 5. Employee logs in; RBAC blocks employee from creating another employee or viewing audit logs
        String empToken = loginAndGetToken("riya@alphatech.in", "Riya@2026!");
        mockMvc.perform(post("/api/v1/employees")
                .header("Authorization", "Bearer " + empToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "employeeCode", "ALP-999", "firstName", "Test", "lastName", "User",
                    "workEmail", "test999@alphatech.in", "initialPassword", "Test@2026!",
                    "joiningDate", LocalDate.now().toString()
                ))))
            .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/audit-logs")
                .header("Authorization", "Bearer " + empToken))
            .andExpect(status().isForbidden());

        // 6. Biometric enrollment REQUIRES consent first
        mockMvc.perform(post("/api/v1/face/enrollment")
                .header("Authorization", "Bearer " + empToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("framesB64", List.of("a", "b", "c")))))
            .andExpect(status().isUnprocessableEntity())
            .andExpect(jsonPath("$.code").value("CONSENT_REQUIRED"));

        mockMvc.perform(post("/api/v1/face/consent")
                .header("Authorization", "Bearer " + empToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("consentGiven", true, "consentVersion", "v1.0"))))
            .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/face/enrollment")
                .header("Authorization", "Bearer " + empToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("framesB64", List.of("a", "b", "c")))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.status").value("ACTIVE"));

        // 7. Geofence rejection outside office radius (~550m away) without exceptionReason
        mockMvc.perform(post("/api/v1/attendance/check-in")
                .header("Authorization", "Bearer " + empToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "idempotencyKey", "out-geo-1",
                    "framesB64", List.of("a", "b", "c"),
                    "latitude", 12.9766, "longitude", 77.5946, "gpsAccuracyMeters", 15.0
                ))))
            .andExpect(status().isUnprocessableEntity())
            .andExpect(jsonPath("$.code").value("OUTSIDE_GEOFENCE_REASON_REQUIRED"));

        // 8. Verified check-in inside geofence + idempotency + duplicate punch block
        mockMvc.perform(post("/api/v1/attendance/check-in")
                .header("Authorization", "Bearer " + empToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "idempotencyKey", "in-key-1",
                    "framesB64", List.of("a", "b", "c"),
                    "latitude", 12.9716, "longitude", 77.5946, "gpsAccuracyMeters", 12.0
                ))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.approvalStatus").value("APPROVED"))
            .andExpect(jsonPath("$.data.faceVerified").value(true));

        // Same idempotency key returns idempotent punch safely
        mockMvc.perform(post("/api/v1/attendance/check-in")
                .header("Authorization", "Bearer " + empToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "idempotencyKey", "in-key-1",
                    "framesB64", List.of("a", "b", "c"),
                    "latitude", 12.9716, "longitude", 77.5946, "gpsAccuracyMeters", 12.0
                ))))
            .andExpect(status().isOk());

        // Different key -> duplicate check-in blocked
        mockMvc.perform(post("/api/v1/attendance/check-in")
                .header("Authorization", "Bearer " + empToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "idempotencyKey", "in-key-2",
                    "framesB64", List.of("a", "b", "c"),
                    "latitude", 12.9716, "longitude", 77.5946, "gpsAccuracyMeters", 12.0
                ))))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.code").value("DUPLICATE_PUNCH"));

        // 9. Break start & end, then check-out
        mockMvc.perform(post("/api/v1/attendance/break")
                .header("Authorization", "Bearer " + empToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("idempotencyKey", "brk-1", "action", "BREAK_START"))))
            .andExpect(status().isOk());

        // Cannot check out while on break
        mockMvc.perform(post("/api/v1/attendance/check-out")
                .header("Authorization", "Bearer " + empToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "idempotencyKey", "out-while-break",
                    "framesB64", List.of("a", "b", "c"),
                    "latitude", 12.9716, "longitude", 77.5946, "gpsAccuracyMeters", 12.0
                ))))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.code").value("BREAK_ACTIVE"));

        mockMvc.perform(post("/api/v1/attendance/break")
                .header("Authorization", "Bearer " + empToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("idempotencyKey", "brk-2", "action", "BREAK_END"))))
            .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/attendance/check-out")
                .header("Authorization", "Bearer " + empToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "idempotencyKey", "out-1",
                    "framesB64", List.of("a", "b", "c"),
                    "latitude", 12.9716, "longitude", 77.5946, "gpsAccuracyMeters", 12.0
                ))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.currentPunchState").value("CHECKED_OUT"));

        // 10. Offline sync NEVER auto-approves delayed/unverified punches
        mockMvc.perform(post("/api/v1/attendance/offline-sync")
                .header("Authorization", "Bearer " + empToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("items", List.of(Map.of(
                    "idempotencyKey", "off-1",
                    "punchType", "CHECK_IN",
                    "clientCapturedAt", Instant.now().minus(1, ChronoUnit.DAYS).toString(),
                    "latitude", 12.9716, "longitude", 77.5946, "gpsAccuracyMeters", 20.0
                ))))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data[0].syncStatus").value("UNDER_REVIEW"));

        // 11. Overnight shift creation & verification across midnight
        MvcResult nightShiftRes = mockMvc.perform(post("/api/v1/shifts")
                .header("Authorization", "Bearer " + alphaAdminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.ofEntries(
                    Map.entry("name", "Night Operations"),
                    Map.entry("shiftType", "NIGHT"),
                    Map.entry("startTime", "22:00"),
                    Map.entry("endTime", "06:00"),
                    Map.entry("overnight", true),
                    Map.entry("gracePeriodMinutes", 15),
                    Map.entry("halfDayThresholdMinutes", 240),
                    Map.entry("fullDayThresholdMinutes", 480),
                    Map.entry("breakDurationMinutes", 60),
                    Map.entry("overtimeEnabled", true),
                    Map.entry("overtimeThresholdMinutes", 30),
                    Map.entry("weeklyOffDays", "SUNDAY"),
                    Map.entry("active", true)
                ))))
            .andExpect(status().isOk())
            .andReturn();
        assertTrue(objectMapper.readTree(nightShiftRes.getResponse().getContentAsString()).path("data").path("overnight").asBoolean());

        // 12. Leave application & HR/Admin approval
        MvcResult ltRes = mockMvc.perform(get("/api/v1/leave-types")
                .header("Authorization", "Bearer " + empToken))
            .andExpect(status().isOk())
            .andReturn();
        String leaveTypeId = objectMapper.readTree(ltRes.getResponse().getContentAsString()).path("data").get(0).path("id").asText();

        MvcResult leaveRes = mockMvc.perform(post("/api/v1/leaves")
                .header("Authorization", "Bearer " + empToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "leaveTypeId", leaveTypeId,
                    "startDate", LocalDate.now().plusDays(5).toString(),
                    "endDate", LocalDate.now().plusDays(6).toString(),
                    "halfDay", false,
                    "reason", "Family function"
                ))))
            .andExpect(status().isOk())
            .andReturn();
        String leaveId = objectMapper.readTree(leaveRes.getResponse().getContentAsString()).path("data").path("id").asText();

        mockMvc.perform(patch("/api/v1/leaves/" + leaveId + "/approve")
                .header("Authorization", "Bearer " + alphaAdminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"remarks\":\"Approved\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.status").value("APPROVED"));

        // 13. Excel & PDF export produce valid binary payloads
        MvcResult xlsx = mockMvc.perform(get("/api/v1/reports/export?format=xlsx")
                .header("Authorization", "Bearer " + alphaAdminToken))
            .andExpect(status().isOk())
            .andReturn();
        assertTrue(xlsx.getResponse().getContentAsByteArray().length > 500);

        MvcResult pdf = mockMvc.perform(get("/api/v1/reports/export?format=pdf")
                .header("Authorization", "Bearer " + alphaAdminToken))
            .andExpect(status().isOk())
            .andReturn();
        assertTrue(new String(pdf.getResponse().getContentAsByteArray(), 0, 4).startsWith("%PDF"));

        // 14. Webhook invalid signature rejected
        mockMvc.perform(post("/api/v1/payments/webhook/razorpay")
                .header("X-Razorpay-Signature", "invalid_sig")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"event\":\"payment.captured\"}"))
            .andExpect(status().isUnauthorized());

        // Valid signed webhook accepted
        String whBody = "{\"event\":\"payment.captured\",\"payload\":{\"payment\":{\"entity\":{\"id\":\"pay_1\",\"order_id\":\"order_missing\"}}}}";
        String validWhSig = RazorpayPaymentProvider.hmacSha256Hex(whBody, "wh_secret_123");
        mockMvc.perform(post("/api/v1/payments/webhook/razorpay")
                .header("X-Razorpay-Signature", validWhSig)
                .contentType(MediaType.APPLICATION_JSON)
                .content(whBody))
            .andExpect(status().isOk());

        // 15. Audited attendance manual correction
        UUID attUuid = attendanceRepository.findByCompanyIdAndEmployeeIdAndAttendanceDate(
            UUID.fromString(companyAId), UUID.fromString(empId), LocalDate.now()
        ).orElseThrow().getId();

        mockMvc.perform(post("/api/v1/attendance/" + attUuid + "/correct")
                .header("Authorization", "Bearer " + alphaAdminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "status", "PRESENT",
                    "totalBreakMinutes", 30,
                    "reason", "Verified supervisor override for late device boot"
                ))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.manualCorrected").value(true));

        mockMvc.perform(get("/api/v1/audit-logs")
                .header("Authorization", "Bearer " + alphaAdminToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.items[0].action").value("ATTENDANCE_CORRECTED"));

        // 16. Overnight shift check-out across midnight on a fresh employee
        MvcResult nightEmpRes = mockMvc.perform(post("/api/v1/employees")
                .header("Authorization", "Bearer " + alphaAdminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "employeeCode", "ALP-102", "firstName", "Arjun", "lastName", "Nair",
                    "workEmail", "arjun@alphatech.in", "initialPassword", "Arjun@2026!",
                    "joiningDate", LocalDate.now().toString(), "branchId", branchId, "roleName", "EMPLOYEE"
                ))))
            .andExpect(status().isOk())
            .andReturn();
        String nightEmpId = objectMapper.readTree(nightEmpRes.getResponse().getContentAsString()).path("data").path("id").asText();
        String nightShiftId = objectMapper.readTree(nightShiftRes.getResponse().getContentAsString()).path("data").path("id").asText();
        String nightEmpToken = loginAndGetToken("arjun@alphatech.in", "Arjun@2026!");

        mockMvc.perform(post("/api/v1/face/consent")
                .header("Authorization", "Bearer " + nightEmpToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("consentGiven", true, "consentVersion", "v1.0"))))
            .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/face/enrollment")
                .header("Authorization", "Bearer " + nightEmpToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("framesB64", List.of("a", "b", "c")))))
            .andExpect(status().isOk());

        // Seed yesterday's active night-shift check-in across midnight
        AttendanceEntity yesterdayNight = new AttendanceEntity();
        yesterdayNight.setCompanyId(UUID.fromString(companyAId));
        yesterdayNight.setEmployeeId(UUID.fromString(nightEmpId));
        yesterdayNight.setBranchId(UUID.fromString(branchId));
        yesterdayNight.setShiftId(UUID.fromString(nightShiftId));
        yesterdayNight.setAttendanceDate(LocalDate.now().minusDays(1));
        yesterdayNight.setStatus("PRESENT");
        yesterdayNight.setCurrentPunchState("CHECKED_IN");
        yesterdayNight.setFirstCheckInAt(Instant.now().minus(10, ChronoUnit.HOURS));
        attendanceRepository.save(yesterdayNight);

        mockMvc.perform(post("/api/v1/attendance/check-out")
                .header("Authorization", "Bearer " + nightEmpToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "idempotencyKey", "night-out-1",
                    "framesB64", List.of("a", "b", "c"),
                    "latitude", 12.9716, "longitude", 77.5946, "gpsAccuracyMeters", 10.0
                ))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.currentPunchState").value("CHECKED_OUT"));

        // 17. Liveness failure rejects punch
        var badLiveness = new FaceServiceLiveness(false, 0.12, "ACTIVE_MULTIFRAME_MOTION_AND_PHOTOMETRIC", false, 3, List.of("STATIC_FRAME_REPLAY_DETECTED"));
        var okQ = new FaceServiceQuality(1, 0.96, 150, 150, 100.0, 125.0, 40.0, 0.9, true, List.of());
        when(faceServiceClient.verify(anyList(), anyString(), anyDouble(), anyBoolean(), any(), any(), nullable(Double.class)))
            .thenReturn(new FaceServiceVerifyResponse(
                "REJECTED", false, 0.0, 0.0, 0.65, "OPENCV_ONNX_SFACE",
                "yunet-2023mar/sface-2021dec", okQ, badLiveness, "STATIC_FRAME_REPLAY_DETECTED", "Liveness failed"
            ));

        mockMvc.perform(post("/api/v1/attendance/check-in")
                .header("Authorization", "Bearer " + nightEmpToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "idempotencyKey", "liveness-fail-1",
                    "framesB64", List.of("a", "b", "c"),
                    "latitude", 12.9716, "longitude", 77.5946, "gpsAccuracyMeters", 10.0
                ))))
            .andExpect(status().isUnprocessableEntity())
            .andExpect(jsonPath("$.code").value("STATIC_FRAME_REPLAY_DETECTED"));

        // 17b. Admin updates face accuracy, checks live face quality, and creates employee with live 3-frame scan
        mockMvc.perform(patch("/api/v1/settings/face-accuracy")
                .header("Authorization", "Bearer " + alphaAdminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "faceDetectionThreshold", 0.72,
                    "faceMatchThreshold", 0.70
                ))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.faceDetectionThreshold").value(0.72))
            .andExpect(jsonPath("$.data.faceMatchThreshold").value(0.70));

        mockMvc.perform(post("/api/v1/face/quality")
                .header("Authorization", "Bearer " + alphaAdminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("framesB64", List.of("dGVzdA==")))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.passed").value(true))
            .andExpect(jsonPath("$.data.faceCount").value(1))
            .andExpect(jsonPath("$.data.bboxX").value(0.28))
            .andExpect(jsonPath("$.data.bboxW").value(0.44));

        MvcResult liveEmpRes = mockMvc.perform(post("/api/v1/employees")
                .header("Authorization", "Bearer " + alphaAdminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.ofEntries(
                    Map.entry("employeeCode", "ALP-103"),
                    Map.entry("firstName", "Photo"),
                    Map.entry("lastName", "Enrolled"),
                    Map.entry("workEmail", "photo@alphatech.in"),
                    Map.entry("initialPassword", "Photo@2026!"),
                    Map.entry("joiningDate", LocalDate.now().toString()),
                    Map.entry("branchId", branchId),
                    Map.entry("roleName", "EMPLOYEE"),
                    Map.entry("annualCtcInr", 240000),
                    Map.entry("pfApplicable", true),
                    Map.entry("esiApplicable", true),
                    Map.entry("faceFramesB64", List.of("dGVzdA==", "dGVzdDI=", "dGVzdDM=")),
                    Map.entry("biometricConsentConfirmed", true)
                ))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.faceEnrollmentStatus").value("ENROLLED"))
            .andExpect(jsonPath("$.data.hasPhoto").value(true))
            .andExpect(jsonPath("$.data.annualCtcInr").value(240000))
            .andReturn();
        String liveEmpId = objectMapper.readTree(liveEmpRes.getResponse().getContentAsString()).path("data").path("id").asText();

        // Admin resets employee login password cleanly via PUT /employees/{id}
        mockMvc.perform(put("/api/v1/employees/" + liveEmpId)
                .header("Authorization", "Bearer " + alphaAdminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "firstName", "Photo",
                    "lastName", "Enrolled",
                    "newPassword", "ResetPass@2026!"
                ))))
            .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("email", "photo@alphatech.in", "password", "Photo@2026!"))))
            .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("email", "photo@alphatech.in", "password", "ResetPass@2026!"))))
            .andExpect(status().isOk());

        // Verify media/<CompanyName>/<EmployeeName>_<id>/ WebP capture archiving & tenant isolation
        mockMvc.perform(get("/api/v1/employees/" + liveEmpId + "/photo")
                .header("Authorization", "Bearer " + alphaAdminToken))
            .andExpect(status().isOk())
            .andExpect(content().contentType("image/webp"));

        mockMvc.perform(get("/api/v1/employees/" + liveEmpId + "/photo")
                .header("Authorization", "Bearer " + betaAdminToken))
            .andExpect(status().isNotFound());

        mockMvc.perform(get("/api/v1/employees/" + liveEmpId + "/media")
                .header("Authorization", "Bearer " + alphaAdminToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data[0].key").value(allOf(
                org.hamcrest.Matchers.containsString("Alpha_Tech_"),
                org.hamcrest.Matchers.containsString("Photo_Enrolled_" + liveEmpId),
                org.hamcrest.Matchers.endsWith(".webp")
            )));

        mockMvc.perform(get("/api/v1/media/stats")
                .header("Authorization", "Bearer " + alphaAdminToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.storageFormat").value("WEBP_320PX_Q58_DEDUP"))
            .andExpect(jsonPath("$.data.totalImages", greaterThanOrEqualTo(1)));

        var okV = new FaceServiceLiveness(true, 0.92, "ACTIVE_MULTIFRAME_MOTION_AND_PHOTOMETRIC", false, 3, List.of());
        when(faceServiceClient.verify(anyList(), anyString(), anyDouble(), anyBoolean(), any(), any(), nullable(Double.class)))
            .thenReturn(new FaceServiceVerifyResponse(
                "VERIFIED", true, 0.95, 0.91, 0.70, "OPENCV_ONNX_SFACE",
                "yunet-2023mar/sface-2021dec", okQ, okV, null, "Face verified successfully."
            ));

        mockMvc.perform(post("/api/v1/employees/" + liveEmpId + "/face-verify")
                .header("Authorization", "Bearer " + alphaAdminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "probeFramesB64", List.of("dGVzdA==", "dGVzdDI=", "dGVzdDM="),
                    "challengeType", "HEAD_MOTION_OR_BLINK"
                ))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.matched").value(true))
            .andExpect(jsonPath("$.data.decision").value("VERIFIED"));

        // 17c. Payroll CTC, PF & ESI configuration, calculation, status workflow, and Excel export
        mockMvc.perform(put("/api/v1/payroll/config")
                .header("Authorization", "Bearer " + alphaAdminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "pfEnabled", true,
                    "esiEnabled", true,
                    "pfEmployeeRate", 12.00,
                    "pfEmployerRate", 12.00,
                    "esiEmployeeRate", 0.75,
                    "esiEmployerRate", 3.25,
                    "basicSalaryPct", 50.00
                ))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.pfEnabled").value(true))
            .andExpect(jsonPath("$.data.esiEnabled").value(true));

        MvcResult payCalcRes = mockMvc.perform(post("/api/v1/payroll/calculate")
                .header("Authorization", "Bearer " + alphaAdminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "payMonth", "2026-11",
                    "prorateByAttendance", false
                ))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.payMonth").value("2026-11"))
            .andExpect(jsonPath("$.data.totalPfEmployeeInr", greaterThan(1000.0)))
            .andExpect(jsonPath("$.data.totalEsiEmployeeInr", greaterThan(100.0)))
            .andReturn();

        JsonNode payRecords = objectMapper.readTree(payCalcRes.getResponse().getContentAsString()).path("data").path("records");
        String livePayRecordId = null;
        for (JsonNode r : payRecords) {
            if (liveEmpId.equals(r.path("employeeId").asText())) {
                livePayRecordId = r.path("id").asText();
                assertTrue(r.path("pfEmployeeInr").asDouble() > 1000.0);
                assertTrue(r.path("esiEmployeeInr").asDouble() > 100.0);
                assertTrue(r.path("netTakeHomeInr").asDouble() > 15000.0);
            }
        }
        assertNotNull(livePayRecordId);

        mockMvc.perform(patch("/api/v1/payroll/" + livePayRecordId + "/status")
                .header("Authorization", "Bearer " + alphaAdminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("status", "PROCESSED"))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.status").value("PROCESSED"));

        // Raise liveEmpId CTC above ₹21,000 monthly wage ceiling -> ESI becomes 0.00 automatically
        mockMvc.perform(put("/api/v1/payroll/employees/" + liveEmpId + "/compensation")
                .header("Authorization", "Bearer " + alphaAdminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "annualCtcInr", 600000,
                    "pfApplicable", true,
                    "esiApplicable", true
                ))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.annualCtcInr").value(600000));

        MvcResult payHighRes = mockMvc.perform(post("/api/v1/payroll/calculate")
                .header("Authorization", "Bearer " + alphaAdminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "payMonth", "2026-12",
                    "prorateByAttendance", false
                ))))
            .andExpect(status().isOk())
            .andReturn();
        for (JsonNode r : objectMapper.readTree(payHighRes.getResponse().getContentAsString()).path("data").path("records")) {
            if (liveEmpId.equals(r.path("employeeId").asText())) {
                assertEquals(0.0, r.path("esiEmployeeInr").asDouble(), 0.01);
                assertTrue(r.path("pfEmployeeInr").asDouble() > 2500.0);
            }
        }

        mockMvc.perform(get("/api/v1/payroll/export?month=2026-12")
                .header("Authorization", "Bearer " + alphaAdminToken))
            .andExpect(status().isOk())
            .andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.containsString("lexpunch-payroll-2026-12.xlsx")));

        // 17d. Super Admin Page Access Control: disable payroll & reports for Alpha Tech -> HTTP 403 PAGE_ACCESS_DISABLED
        mockMvc.perform(get("/api/v1/companies/pages-catalog")
                .header("Authorization", "Bearer " + superToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$..key", hasItem("payroll")));

        List<String> withoutPayroll = List.of(
            "overview", "branches", "departments", "employees",
            "attendance", "shifts", "leaves", "geofences",
            "subscriptions", "notifications", "settings", "audit_logs"
        );
        mockMvc.perform(put("/api/v1/companies/" + companyAId + "/page-access")
                .header("Authorization", "Bearer " + superToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("enabledPages", withoutPayroll))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.enabledPages", not(hasItem("payroll"))));

        mockMvc.perform(get("/api/v1/auth/me")
                .header("Authorization", "Bearer " + alphaAdminToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.enabledPages", not(hasItem("payroll"))));

        mockMvc.perform(get("/api/v1/payroll?month=2026-12")
                .header("Authorization", "Bearer " + alphaAdminToken))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.code").value("PAGE_ACCESS_DISABLED"));

        mockMvc.perform(get("/api/v1/reports/monthly?year=2026&month=12")
                .header("Authorization", "Bearer " + alphaAdminToken))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.code").value("PAGE_ACCESS_DISABLED"));

        // Beta Corp remains unaffected (cross-company isolation of Page Access)
        mockMvc.perform(get("/api/v1/payroll?month=2026-12")
                .header("Authorization", "Bearer " + betaAdminToken))
            .andExpect(status().isOk());

        // Restore all pages for Alpha Tech
        List<String> allPages = List.of(
            "overview", "branches", "departments", "employees",
            "attendance", "shifts", "leaves", "payroll", "geofences",
            "reports", "subscriptions", "notifications", "settings", "audit_logs"
        );
        mockMvc.perform(put("/api/v1/companies/" + companyAId + "/page-access")
                .header("Authorization", "Bearer " + superToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("enabledPages", allPages))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.enabledPages", hasItem("payroll")));

        mockMvc.perform(get("/api/v1/payroll?month=2026-12")
                .header("Authorization", "Bearer " + alphaAdminToken))
            .andExpect(status().isOk());

        // 17e. AttendanceService fixes: offline sequence validation, exception approve/reject state transition, & correction recalculation
        String liveEmpToken = loginAndGetToken("photo@alphatech.in", "ResetPass@2026!");

        // Invalid offline sequence returns REJECTED cleanly without breaking batch
        mockMvc.perform(post("/api/v1/attendance/offline-sync")
                .header("Authorization", "Bearer " + liveEmpToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("items", List.of(Map.of(
                    "idempotencyKey", "off-invalid-seq-1",
                    "punchType", "CHECK_OUT",
                    "clientCapturedAt", Instant.now().minus(10, ChronoUnit.MINUTES).toString(),
                    "latitude", 12.9716, "longitude", 77.5946, "gpsAccuracyMeters", 15.0
                ))))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data[0].syncStatus").value("REJECTED"));

        // Outside-geofence exception check-in creates UNDER_REVIEW, then approval updates both punch & attendance status
        mockMvc.perform(post("/api/v1/attendance/check-in")
                .header("Authorization", "Bearer " + liveEmpToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "idempotencyKey", "live-exc-in-1",
                    "framesB64", List.of("dGVzdA==", "dGVzdDI=", "dGVzdDM="),
                    "latitude", 12.9766, "longitude", 77.5946, "gpsAccuracyMeters", 12.0,
                    "exceptionReason", "Client site check-in"
                ))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.approvalStatus").value("UNDER_REVIEW"));

        MvcResult excListRes = mockMvc.perform(get("/api/v1/attendance/exceptions?status=PENDING")
                .header("Authorization", "Bearer " + alphaAdminToken))
            .andExpect(status().isOk())
            .andReturn();
        String inExceptionId = null;
        for (JsonNode item : objectMapper.readTree(excListRes.getResponse().getContentAsString()).path("data").path("items")) {
            if (liveEmpId.equals(item.path("employeeId").asText())) {
                inExceptionId = item.path("id").asText();
                break;
            }
        }
        assertNotNull(inExceptionId);

        mockMvc.perform(patch("/api/v1/attendance/exceptions/" + inExceptionId + "/review")
                .header("Authorization", "Bearer " + alphaAdminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("decision", "APPROVED", "remarks", "Verified client visit"))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.status").value("APPROVED"));

        MvcResult histAfterApprove = mockMvc.perform(get("/api/v1/attendance/history?employeeId=" + liveEmpId)
                .header("Authorization", "Bearer " + alphaAdminToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.items[0].status", is(not("UNDER_REVIEW"))))
            .andReturn();
        String liveAttId = objectMapper.readTree(histAfterApprove.getResponse().getContentAsString())
            .path("data").path("items").get(0).path("id").asText();

        mockMvc.perform(get("/api/v1/attendance/punches?employeeId=" + liveEmpId)
                .header("Authorization", "Bearer " + alphaAdminToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.items[0].approvalStatus").value("APPROVED"));

        // Reject check-out exception -> marks punch REJECTED and reverts state back to CHECKED_IN
        mockMvc.perform(post("/api/v1/attendance/check-out")
                .header("Authorization", "Bearer " + liveEmpToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "idempotencyKey", "live-exc-out-1",
                    "framesB64", List.of("dGVzdA==", "dGVzdDI=", "dGVzdDM="),
                    "latitude", 12.9766, "longitude", 77.5946, "gpsAccuracyMeters", 12.0,
                    "exceptionReason", "Late outside check-out"
                ))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.approvalStatus").value("UNDER_REVIEW"));

        MvcResult excOutListRes = mockMvc.perform(get("/api/v1/attendance/exceptions?status=PENDING")
                .header("Authorization", "Bearer " + alphaAdminToken))
            .andExpect(status().isOk())
            .andReturn();
        String outExceptionId = null;
        for (JsonNode item : objectMapper.readTree(excOutListRes.getResponse().getContentAsString()).path("data").path("items")) {
            if (liveEmpId.equals(item.path("employeeId").asText())) {
                outExceptionId = item.path("id").asText();
                break;
            }
        }
        assertNotNull(outExceptionId);

        mockMvc.perform(patch("/api/v1/attendance/exceptions/" + outExceptionId + "/review")
                .header("Authorization", "Bearer " + alphaAdminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("decision", "REJECTED", "remarks", "Unverified location"))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.status").value("REJECTED"));

        mockMvc.perform(get("/api/v1/attendance/history?employeeId=" + liveEmpId)
                .header("Authorization", "Bearer " + alphaAdminToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.items[0].currentPunchState").value("CHECKED_IN"));

        mockMvc.perform(get("/api/v1/attendance/punches?employeeId=" + liveEmpId)
                .header("Authorization", "Bearer " + alphaAdminToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.items[0].approvalStatus").value("REJECTED"));

        // Correction rejects out-of-order times and recalculates shift lateMinutes + workMinutes via company timezone
        java.time.ZoneId ist = java.time.ZoneId.of("Asia/Kolkata");
        LocalDate liveAttDate = LocalDate.parse(
            objectMapper.readTree(histAfterApprove.getResponse().getContentAsString())
                .path("data").path("items").get(0).path("attendanceDate").asText()
        );
        Instant badIn = liveAttDate.atTime(18, 0).atZone(ist).toInstant();
        Instant badOut = liveAttDate.atTime(9, 0).atZone(ist).toInstant();
        mockMvc.perform(post("/api/v1/attendance/" + liveAttId + "/correct")
                .header("Authorization", "Bearer " + alphaAdminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "firstCheckInAt", badIn.toString(),
                    "lastCheckOutAt", badOut.toString(),
                    "reason", "Invalid reversed timestamps test"
                ))))
            .andExpect(status().isUnprocessableEntity())
            .andExpect(jsonPath("$.code").value("INVALID_TIME_RANGE"));

        Instant goodIn = liveAttDate.atTime(9, 5).atZone(ist).toInstant();
        Instant goodOut = liveAttDate.atTime(18, 5).atZone(ist).toInstant();
        mockMvc.perform(post("/api/v1/attendance/" + liveAttId + "/correct")
                .header("Authorization", "Bearer " + alphaAdminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "firstCheckInAt", goodIn.toString(),
                    "lastCheckOutAt", goodOut.toString(),
                    "totalBreakMinutes", 60,
                    "reason", "Regularized check-in/out"
                ))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.lateMinutes").value(0))
            .andExpect(jsonPath("$.data.totalWorkMinutes").value(480));

        // 18. Subscription active employee limit enforced on Starter (max 25: 3 existing + 22 = 25)
        for (int idx = 4; idx <= 25; idx++) {
            mockMvc.perform(post("/api/v1/employees")
                    .header("Authorization", "Bearer " + alphaAdminToken)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(Map.of(
                        "employeeCode", "ALP-" + (100 + idx),
                        "firstName", "Emp" + idx, "lastName", "Worker",
                        "workEmail", "emp" + idx + "@alphatech.in",
                        "initialPassword", "Worker@2026!",
                        "joiningDate", LocalDate.now().toString(),
                        "branchId", branchId, "roleName", "EMPLOYEE"
                    ))))
                .andExpect(status().isOk());
        }
        mockMvc.perform(post("/api/v1/employees")
                .header("Authorization", "Bearer " + alphaAdminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "employeeCode", "ALP-OVER",
                    "firstName", "Over", "lastName", "Limit",
                    "workEmail", "over@alphatech.in",
                    "initialPassword", "Worker@2026!",
                    "joiningDate", LocalDate.now().toString(),
                    "branchId", branchId, "roleName", "EMPLOYEE"
                ))))
            .andExpect(status().isUnprocessableEntity())
            .andExpect(jsonPath("$.code").value("SUBSCRIPTION_LIMIT_REACHED"));

        // 19. Fallback admin dashboard ports (e.g. localhost:5174) are allowed cleanly by CORS origin patterns
        mockMvc.perform(post("/api/v1/auth/login")
                .header("Origin", "http://localhost:5174")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "email", "superadmin@lexpunch.in",
                    "password", "SuperAdmin@2026!"
                ))))
            .andExpect(status().isOk())
            .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:5174"));

        // 20. SUPER_ADMIN can edit company and reset a tenant's company admin password; non-super-admins are forbidden
        mockMvc.perform(patch("/api/v1/companies/" + companyBId + "/admin-password")
                .header("Authorization", "Bearer " + alphaAdminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("newPassword", "HackedPass@2026!"))))
            .andExpect(status().isForbidden());

        mockMvc.perform(patch("/api/v1/companies/" + companyBId + "/admin-password")
                .header("Authorization", "Bearer " + superToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("newPassword", "short"))))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

        mockMvc.perform(patch("/api/v1/companies/" + companyBId + "/admin-password")
                .header("Authorization", "Bearer " + superToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("newPassword", "BetaUpdated@2026!"))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.adminEmail").value("admin@betacorp.in"));

        mockMvc.perform(post("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("email", "admin@betacorp.in", "password", "Beta@2026!"))))
            .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("email", "admin@betacorp.in", "password", "BetaUpdated@2026!"))))
            .andExpect(status().isOk());

        // 21. SUPER_ADMIN can adjust company employee seat limit (custom override) and enforce it cleanly
        mockMvc.perform(patch("/api/v1/companies/" + companyAId + "/employee-limit")
                .header("Authorization", "Bearer " + alphaAdminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("maxEmployees", 100))))
            .andExpect(status().isForbidden());

        mockMvc.perform(patch("/api/v1/companies/" + companyAId + "/employee-limit")
                .header("Authorization", "Bearer " + superToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("maxEmployees", 26))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.maxEmployeesOverride").value(26))
            .andExpect(jsonPath("$.data.maxEmployeesLimit").value(26));

        mockMvc.perform(post("/api/v1/employees")
                .header("Authorization", "Bearer " + alphaAdminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "employeeCode", "ALP-26",
                    "firstName", "Emp26", "lastName", "Extra",
                    "workEmail", "emp26@alphatech.in",
                    "initialPassword", "Worker@2026!",
                    "joiningDate", LocalDate.now().toString(),
                    "branchId", branchId, "roleName", "EMPLOYEE"
                ))))
            .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/employees")
                .header("Authorization", "Bearer " + alphaAdminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "employeeCode", "ALP-27",
                    "firstName", "Emp27", "lastName", "OverCustom",
                    "workEmail", "emp27@alphatech.in",
                    "initialPassword", "Worker@2026!",
                    "joiningDate", LocalDate.now().toString(),
                    "branchId", branchId, "roleName", "EMPLOYEE"
                ))))
            .andExpect(status().isUnprocessableEntity())
            .andExpect(jsonPath("$.code").value("SUBSCRIPTION_LIMIT_REACHED"));
    }
}
