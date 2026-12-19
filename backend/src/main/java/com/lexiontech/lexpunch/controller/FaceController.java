package com.lexiontech.lexpunch.controller;

import com.lexiontech.lexpunch.common.ApiResponse;
import com.lexiontech.lexpunch.dto.BiometricDtos.*;
import static com.lexiontech.lexpunch.dto.BiometricDtos.BIOMETRIC_NOTICE_V1;
import com.lexiontech.lexpunch.security.LexPunchPrincipal;
import com.lexiontech.lexpunch.service.FaceBiometricService;
import com.lexiontech.lexpunch.service.FaceServiceClient;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/face")
@Tag(name = "Face Biometrics", description = "Biometric consent, face enrollment, verification, liveness challenge, and template revocation")
public class FaceController {

    private final FaceBiometricService faceBiometricService;
    private final FaceServiceClient faceServiceClient;

    public FaceController(FaceBiometricService faceBiometricService, FaceServiceClient faceServiceClient) {
        this.faceBiometricService = faceBiometricService;
        this.faceServiceClient = faceServiceClient;
    }

    @GetMapping("/notice")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<Map<String, String>> getBiometricNotice() {
        return ApiResponse.ok(Map.of(
            "consentVersion", "v1.0",
            "noticeText", BIOMETRIC_NOTICE_V1
        ));
    }

    @PostMapping("/consent")
    @PreAuthorize("hasAuthority('PERM_ATTENDANCE_PUNCH')")
    public ApiResponse<ConsentDto> submitConsent(@Valid @RequestBody ConsentRequest req, HttpServletRequest httpReq) {
        return ApiResponse.ok("Biometric consent recorded", faceBiometricService.recordConsent(req, httpReq.getRemoteAddr()));
    }

    @PostMapping("/liveness/session")
    @PreAuthorize("hasAuthority('PERM_ATTENDANCE_PUNCH')")
    public ApiResponse<Map<String, Object>> createLivenessSession(@RequestBody(required = false) Map<String, String> body) {
        String challenge = body != null ? body.get("challengeType") : null;
        return ApiResponse.ok(faceServiceClient.createLivenessSession(challenge));
    }

    @PostMapping("/quality")
    @PreAuthorize("hasAnyAuthority('PERM_ATTENDANCE_PUNCH','PERM_EMPLOYEE_WRITE')")
    public ApiResponse<FaceQualityResultDto> checkQuality(@Valid @RequestBody FaceQualityCheckRequest req) {
        return ApiResponse.ok(faceBiometricService.checkFaceQuality(req));
    }

    @PostMapping("/enrollment")
    @PreAuthorize("hasAuthority('PERM_ATTENDANCE_PUNCH')")
    public ApiResponse<FaceEnrollmentResultDto> enrollFace(@Valid @RequestBody EnrollFaceRequest req) {
        return ApiResponse.ok("Face enrolled successfully", faceBiometricService.enrollFace(req));
    }

    @PostMapping("/verify")
    @PreAuthorize("hasAuthority('PERM_ATTENDANCE_PUNCH')")
    public ApiResponse<FaceVerificationResultDto> verifyFace(@Valid @RequestBody VerifyFaceRequest req) {
        return ApiResponse.ok(faceBiometricService.verifyCurrentEmployeeFace(req));
    }

    @DeleteMapping("/templates/{id}")
    @PreAuthorize("hasAnyAuthority('PERM_ATTENDANCE_PUNCH','PERM_FACE_ADMIN_REVOKE')")
    public ApiResponse<Void> revokeTemplate(
        @PathVariable UUID id,
        @RequestParam(required = false) String reason,
        @AuthenticationPrincipal LexPunchPrincipal principal
    ) {
        faceBiometricService.revokeTemplate(id, principal.getUserId(), reason);
        return ApiResponse.ok("Face template revoked", null);
    }
}
