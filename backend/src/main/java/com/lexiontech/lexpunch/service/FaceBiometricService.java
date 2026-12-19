package com.lexiontech.lexpunch.service;

import com.lexiontech.lexpunch.common.AesGcmCryptoService;
import com.lexiontech.lexpunch.common.BusinessRuleException;
import com.lexiontech.lexpunch.common.ResourceNotFoundException;
import com.lexiontech.lexpunch.config.AppProperties;
import com.lexiontech.lexpunch.domain.*;
import com.lexiontech.lexpunch.dto.BiometricDtos.*;
import static com.lexiontech.lexpunch.dto.BiometricDtos.BIOMETRIC_NOTICE_V1;
import com.lexiontech.lexpunch.repository.*;
import com.lexiontech.lexpunch.security.TenantGuard;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;

@Service
public class FaceBiometricService {

    private final FaceConsentRepository consentRepository;
    private final FaceTemplateRepository templateRepository;
    private final EmployeeRepository employeeRepository;
    private final CompanyRepository companyRepository;
    private final DeviceRepository deviceRepository;
    private final FaceServiceClient faceServiceClient;
    private final MediaArchiveService mediaArchiveService;
    private final AesGcmCryptoService cryptoService;
    private final AppProperties appProperties;
    private final TenantGuard tenantGuard;
    private final AuditService auditService;

    public FaceBiometricService(
        FaceConsentRepository consentRepository,
        FaceTemplateRepository templateRepository,
        EmployeeRepository employeeRepository,
        CompanyRepository companyRepository,
        DeviceRepository deviceRepository,
        FaceServiceClient faceServiceClient,
        MediaArchiveService mediaArchiveService,
        AesGcmCryptoService cryptoService,
        AppProperties appProperties,
        TenantGuard tenantGuard,
        AuditService auditService
    ) {
        this.consentRepository = consentRepository;
        this.templateRepository = templateRepository;
        this.employeeRepository = employeeRepository;
        this.companyRepository = companyRepository;
        this.deviceRepository = deviceRepository;
        this.faceServiceClient = faceServiceClient;
        this.mediaArchiveService = mediaArchiveService;
        this.cryptoService = cryptoService;
        this.appProperties = appProperties;
        this.tenantGuard = tenantGuard;
        this.auditService = auditService;
    }

    @Transactional
    public ConsentDto recordConsent(ConsentRequest req, String ipAddress) {
        UUID companyId = tenantGuard.requireCompanyId();
        UUID employeeId = tenantGuard.requireEmployeeId();

        EmployeeEntity emp = employeeRepository.findByIdAndCompanyIdAndDeletedAtIsNull(employeeId, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Employee profile not found."));

        if (Boolean.FALSE.equals(req.consentGiven())) {
            // Withdraw active consent and revoke templates immediately
            consentRepository.findTopByCompanyIdAndEmployeeIdAndConsentGivenTrueAndWithdrawnAtIsNullOrderByConsentedAtDesc(companyId, employeeId)
                .ifPresent(existing -> {
                    existing.setWithdrawnAt(Instant.now());
                    existing.setWithdrawalReason(req.withdrawalReason() != null ? req.withdrawalReason() : "Withdrawn by employee");
                    consentRepository.save(existing);
                });
            revokeEmployeeTemplatesInternal(companyId, employeeId, null, "Employee withdrew biometric consent");
            emp.setFaceEnrollmentStatus("REVOKED");
            emp.setPhotoMediaPath(null);
            employeeRepository.save(emp);
            mediaArchiveService.purgeEmployeeMedia(companyId, emp);
        }

        FaceConsentEntity c = new FaceConsentEntity();
        c.setCompanyId(companyId);
        c.setEmployeeId(employeeId);
        c.setConsentVersion(req.consentVersion());
        c.setNoticeTextHash(AuthService.sha256Hex(BIOMETRIC_NOTICE_V1));
        c.setConsentGiven(Boolean.TRUE.equals(req.consentGiven()));
        c.setConsentedAt(Instant.now());
        if (!c.isConsentGiven()) {
            c.setWithdrawnAt(Instant.now());
            c.setWithdrawalReason(req.withdrawalReason());
        }
        c.setIpAddress(ipAddress);
        c.setDeviceId(req.deviceId());
        c = consentRepository.save(c);

        auditService.record(companyId, c.isConsentGiven() ? "BIOMETRIC_CONSENT_GIVEN" : "BIOMETRIC_CONSENT_WITHDRAWN",
            "FACE_CONSENT", c.getId(), null, Map.of("employeeId", employeeId.toString(), "consentVersion", req.consentVersion()), null);

        return new ConsentDto(c.getId(), employeeId, c.getConsentVersion(), c.isConsentGiven(), c.getConsentedAt(), c.getWithdrawnAt(), BIOMETRIC_NOTICE_V1);
    }

    @Transactional
    public FaceEnrollmentResultDto enrollFace(EnrollFaceRequest req) {
        UUID companyId = tenantGuard.requireCompanyId();
        UUID employeeId = tenantGuard.requireEmployeeId();

        EmployeeEntity emp = employeeRepository.findByIdAndCompanyIdAndDeletedAtIsNull(employeeId, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Employee profile not found."));
        if (!"ACTIVE".equals(emp.getStatus())) {
            throw new BusinessRuleException("ACCOUNT_INACTIVE", "Inactive employees cannot enroll face biometrics.");
        }

        FaceConsentEntity consent = consentRepository
            .findTopByCompanyIdAndEmployeeIdAndConsentGivenTrueAndWithdrawnAtIsNullOrderByConsentedAtDesc(companyId, employeeId)
            .orElseThrow(() -> new BusinessRuleException("CONSENT_REQUIRED", "Explicit biometric processing consent is required before face enrollment."));

        CompanyEntity company = companyRepository.findByIdAndDeletedAtIsNull(companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Company not found."));

        FaceServiceEnrollResponse svcResp = faceServiceClient.enroll(
            req.framesB64(),
            company.isRequireFaceLiveness(),
            req.challengeType(),
            company.getFaceDetectionThreshold().doubleValue()
        );

        return persistEnrolledTemplate(
            companyId, emp, consent, svcResp,
            req.framesB64().get(0),
            "FACE_ENROLLED", "Biometric face template enrolled"
        );
    }

    @Transactional(readOnly = true)
    public FaceQualityResultDto checkFaceQuality(FaceQualityCheckRequest req) {
        UUID companyId = tenantGuard.requireCompanyId();
        CompanyEntity company = companyRepository.findByIdAndDeletedAtIsNull(companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Company not found."));

        FaceServiceQualityResponse svc = faceServiceClient.checkQuality(
            req.framesB64(),
            req.challengeType(),
            company.getFaceDetectionThreshold().doubleValue()
        );
        FaceServiceQuality q = svc.quality();
        return new FaceQualityResultDto(
            q != null ? q.face_count() : 0,
            q != null ? q.detection_confidence() : 0.0,
            q != null ? q.face_width_px() : 0,
            q != null ? q.face_height_px() : 0,
            q != null ? q.blur_variance() : 0.0,
            q != null ? q.brightness() : 0.0,
            q != null ? q.frontal_symmetry_score() : 0.0,
            q != null && q.passed(),
            q != null && q.issues() != null ? q.issues() : List.of("NO_FACE_DETECTED"),
            svc.provider(),
            q != null ? q.bbox_x() : null,
            q != null ? q.bbox_y() : null,
            q != null ? q.bbox_w() : null,
            q != null ? q.bbox_h() : null
        );
    }

    @Transactional
    public FaceVerificationResultDto verifyEmployeeByAdmin(UUID employeeId, VerifyFaceRequest req) {
        UUID companyId = tenantGuard.requireCompanyId();
        return verifyEmployeeFace(companyId, employeeId, req.probeFramesB64(), req.challengeType(), req.livenessSessionId());
    }

    /**
     * Admin-assisted biometric template enrollment from uploaded portrait photo or live multi-frame camera scan.
     */
    @Transactional
    public FaceEnrollmentResultDto enrollEmployeePhotoByAdmin(
        UUID companyId,
        UUID employeeId,
        String photoB64,
        Boolean consentConfirmed,
        String ipAddress
    ) {
        if (photoB64 == null || photoB64.isBlank()) {
            throw new BusinessRuleException("FACE_PHOTO_REQUIRED", "A clear portrait image is required for face enrollment.");
        }
        return enrollEmployeeFramesByAdmin(companyId, employeeId, List.of(photoB64.trim()), consentConfirmed, ipAddress);
    }

    @Transactional
    public FaceEnrollmentResultDto enrollEmployeeFramesByAdmin(
        UUID companyId,
        UUID employeeId,
        List<String> rawFramesB64,
        Boolean consentConfirmed,
        String ipAddress
    ) {
        List<String> frames = rawFramesB64 == null
            ? List.of()
            : rawFramesB64.stream().filter(Objects::nonNull).map(String::trim).filter(s -> !s.isBlank()).toList();
        if (frames.isEmpty()) {
            throw new BusinessRuleException("FACE_PHOTO_REQUIRED", "At least one clear face frame is required for enrollment.");
        }
        if (!Boolean.TRUE.equals(consentConfirmed)) {
            throw new BusinessRuleException("CONSENT_REQUIRED", "Confirm employee biometric processing consent before enrolling face biometrics.");
        }

        EmployeeEntity emp = employeeRepository.findByIdAndCompanyIdAndDeletedAtIsNull(employeeId, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Employee profile not found."));
        if (!"ACTIVE".equals(emp.getStatus())) {
            throw new BusinessRuleException("ACCOUNT_INACTIVE", "Inactive employees cannot enroll face biometrics.");
        }

        CompanyEntity company = companyRepository.findByIdAndDeletedAtIsNull(companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Company not found."));

        boolean multiFrameLive = frames.size() >= 2;
        boolean requireLiveness = multiFrameLive && company.isRequireFaceLiveness();
        String challengeType = multiFrameLive ? "HEAD_MOTION_OR_BLINK" : "ADMIN_PHOTO_UPLOAD";

        FaceServiceEnrollResponse svcResp = faceServiceClient.enroll(
            frames,
            requireLiveness,
            challengeType,
            company.getFaceDetectionThreshold().doubleValue()
        );

        if (!svcResp.success() || svcResp.template_b64() == null) {
            String code = svcResp.failure_code() != null ? svcResp.failure_code() : "ENROLLMENT_FAILED";
            throw new BusinessRuleException(code, svcResp.message());
        }

        FaceConsentEntity consent = new FaceConsentEntity();
        consent.setCompanyId(companyId);
        consent.setEmployeeId(employeeId);
        consent.setConsentVersion(multiFrameLive ? "admin-live-scan-v1.0" : "admin-assisted-v1.0");
        consent.setNoticeTextHash(AuthService.sha256Hex(BIOMETRIC_NOTICE_V1));
        consent.setConsentGiven(true);
        consent.setConsentedAt(Instant.now());
        consent.setIpAddress(ipAddress);
        consent = consentRepository.save(consent);

        auditService.record(companyId, "BIOMETRIC_CONSENT_GIVEN", "FACE_CONSENT", consent.getId(), null,
            Map.of("employeeId", employeeId.toString(), "consentVersion", consent.getConsentVersion()),
            multiFrameLive ? "Admin live camera enrollment consent" : "Admin-assisted onboarding consent");

        return persistEnrolledTemplate(
            companyId, emp, consent, svcResp,
            frames.get(0),
            "ADMIN_FACE_ENROLLED",
            multiFrameLive ? "Employee face enrolled via admin live camera scan" : "Employee face enrolled from admin uploaded photo"
        );
    }

    private FaceEnrollmentResultDto persistEnrolledTemplate(
        UUID companyId,
        EmployeeEntity emp,
        FaceConsentEntity consent,
        FaceServiceEnrollResponse svcResp,
        String rawFallbackFrameB64,
        String auditAction,
        String auditReason
    ) {
        if (!svcResp.success() || svcResp.template_b64() == null) {
            String code = svcResp.failure_code() != null ? svcResp.failure_code() : "ENROLLMENT_FAILED";
            throw new BusinessRuleException(code, svcResp.message());
        }

        for (FaceTemplateEntity old : templateRepository.findByCompanyIdAndEmployeeIdAndStatus(companyId, emp.getId(), "ACTIVE")) {
            old.setStatus("SUPERSEDED");
            templateRepository.save(old);
        }

        byte[] rawTemplateBytes = Base64.getDecoder().decode(svcResp.template_b64());
        AesGcmCryptoService.EncryptedPayload encrypted = cryptoService.encrypt(rawTemplateBytes);

        FaceTemplateEntity ft = new FaceTemplateEntity();
        ft.setCompanyId(companyId);
        ft.setEmployeeId(emp.getId());
        ft.setConsentId(consent.getId());
        ft.setProvider(svcResp.provider());
        ft.setModelVersion(svcResp.model_version());
        ft.setEncryptedTemplate(encrypted.ciphertext());
        ft.setTemplateIv(encrypted.iv());
        ft.setKeyVersion(encrypted.keyVersion());
        ft.setQualityScore(BigDecimal.valueOf(svcResp.quality() != null ? svcResp.quality().detection_confidence() : 0.0));
        ft.setLivenessVerified(svcResp.liveness() != null && svcResp.liveness().passed());
        ft.setStatus("ACTIVE");
        ft = templateRepository.save(ft);

        String mediaKey = mediaArchiveService.storeCapturedFace(
            companyId, emp, "enroll", svcResp.compressed_image_b64(), rawFallbackFrameB64
        );
        if (mediaKey != null) {
            emp.setPhotoMediaPath(mediaKey);
        }

        emp.setFaceEnrollmentStatus("ENROLLED");
        emp.setFaceEnrolledAt(Instant.now());
        emp.setFailedFaceAttempts(0);
        emp.setFaceLockedUntil(null);
        employeeRepository.save(emp);

        auditService.record(companyId, auditAction, "FACE_TEMPLATE", ft.getId(), null,
            Map.of("employeeId", emp.getId().toString(), "provider", ft.getProvider(), "livenessVerified", ft.isLivenessVerified()),
            auditReason);

        return new FaceEnrollmentResultDto(
            ft.getId(), ft.getStatus(), ft.getProvider(), ft.getModelVersion(),
            ft.getQualityScore(), ft.isLivenessVerified(), ft.getCreatedAt(), svcResp.message()
        );
    }

    @Transactional
    public FaceVerificationResultDto verifyCurrentEmployeeFace(VerifyFaceRequest req) {
        UUID companyId = tenantGuard.requireCompanyId();
        UUID employeeId = tenantGuard.requireEmployeeId();
        return verifyEmployeeFace(companyId, employeeId, req.probeFramesB64(), req.challengeType(), req.livenessSessionId());
    }

    @Transactional
    public FaceVerificationResultDto verifyEmployeeFace(
        UUID companyId,
        UUID employeeId,
        List<String> probeFramesB64,
        String challengeType,
        String livenessSessionId
    ) {
        EmployeeEntity emp = employeeRepository.findByIdAndCompanyIdAndDeletedAtIsNull(employeeId, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Employee not found."));
        if (!"ACTIVE".equals(emp.getStatus())) {
            throw new BusinessRuleException(HttpStatus.FORBIDDEN, "ACCOUNT_INACTIVE", "Employee account is inactive.");
        }
        if (emp.getFaceLockedUntil() != null && emp.getFaceLockedUntil().isAfter(Instant.now())) {
            throw new BusinessRuleException(HttpStatus.TOO_MANY_REQUESTS, "FACE_VERIFICATION_LOCKED",
                "Too many failed face verification attempts. Please wait or submit a manual attendance request.");
        }

        FaceTemplateEntity activeTemplate = templateRepository
            .findTopByCompanyIdAndEmployeeIdAndStatusOrderByCreatedAtDesc(companyId, employeeId, "ACTIVE")
            .orElseThrow(() -> new BusinessRuleException("FACE_NOT_ENROLLED", "Employee has not enrolled a face template."));

        CompanyEntity company = companyRepository.findByIdAndDeletedAtIsNull(companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Company not found."));

        byte[] decrypted = cryptoService.decrypt(activeTemplate.getEncryptedTemplate(), activeTemplate.getTemplateIv());
        String templateB64 = Base64.getEncoder().encodeToString(decrypted);

        FaceServiceVerifyResponse svc = faceServiceClient.verify(
            probeFramesB64,
            templateB64,
            company.getFaceMatchThreshold().doubleValue(),
            company.isRequireFaceLiveness(),
            challengeType,
            livenessSessionId,
            company.getFaceDetectionThreshold().doubleValue()
        );

        if ("VERIFIED".equals(svc.decision()) && svc.matched()) {
            emp.setFailedFaceAttempts(0);
            emp.setFaceLockedUntil(null);
            employeeRepository.save(emp);
        } else {
            int fails = emp.getFailedFaceAttempts() + 1;
            emp.setFailedFaceAttempts(fails);
            if (fails >= appProperties.biometric().maxFailedAttempts()) {
                emp.setFaceLockedUntil(Instant.now().plusSeconds(appProperties.biometric().lockoutMinutes() * 60L));
            }
            employeeRepository.save(emp);
        }

        return new FaceVerificationResultDto(
            svc.decision(),
            svc.matched(),
            svc.confidence(),
            svc.liveness() != null && svc.liveness().passed(),
            svc.liveness() != null ? svc.liveness().score() : 0.0,
            svc.provider(),
            svc.failure_code(),
            svc.message(),
            svc.compressed_image_b64(),
            svc.compressed_format()
        );
    }

    @Transactional
    public void revokeTemplate(UUID templateId, UUID actorUserId, String reason) {
        UUID companyId = tenantGuard.requireCompanyId();
        FaceTemplateEntity ft = templateRepository.findByIdAndCompanyId(templateId, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Face template not found."));

        // If employee role, ensure employee only revokes own template
        if (tenantGuard.hasRole("EMPLOYEE") && !tenantGuard.hasRole("COMPANY_ADMIN") && !tenantGuard.hasRole("HR_MANAGER")) {
            UUID myEmpId = tenantGuard.requireEmployeeId();
            if (!myEmpId.equals(ft.getEmployeeId())) {
                throw new BusinessRuleException(HttpStatus.FORBIDDEN, "FORBIDDEN", "Cannot revoke another employee's template.");
            }
        }

        ft.setStatus("REVOKED");
        ft.setRevokedAt(Instant.now());
        ft.setRevokedBy(actorUserId);
        ft.setRevocationReason(reason != null ? reason : "Revoked");
        templateRepository.save(ft);

        employeeRepository.findByIdAndCompanyIdAndDeletedAtIsNull(ft.getEmployeeId(), companyId).ifPresent(emp -> {
            emp.setFaceEnrollmentStatus("REVOKED");
            employeeRepository.save(emp);
        });

        auditService.record(companyId, "FACE_TEMPLATE_REVOKED", "FACE_TEMPLATE", ft.getId(), null,
            Map.of("employeeId", ft.getEmployeeId().toString()), reason);
    }

    @Transactional
    public DeviceDto registerDevice(DeviceRegisterRequest req) {
        UUID companyId = tenantGuard.requireCompanyId();
        UUID employeeId = tenantGuard.requireEmployeeId();

        DeviceEntity device = deviceRepository
            .findByCompanyIdAndEmployeeIdAndDeviceIdentifier(companyId, employeeId, req.deviceIdentifier().trim())
            .orElseGet(DeviceEntity::new);

        device.setCompanyId(companyId);
        device.setEmployeeId(employeeId);
        device.setDeviceIdentifier(req.deviceIdentifier().trim());
        device.setPlatform(req.platform().trim().toUpperCase());
        device.setDeviceModel(req.deviceModel());
        device.setOsVersion(req.osVersion());
        device.setAppVersion(req.appVersion());
        if (req.fcmToken() != null && !req.fcmToken().isBlank()) {
            device.setFcmToken(req.fcmToken());
        }
        device.setLastSeenAt(Instant.now());
        device = deviceRepository.save(device);

        return new DeviceDto(
            device.getId(), device.getDeviceIdentifier(), device.getPlatform(),
            device.getDeviceModel(), device.getOsVersion(), device.getAppVersion(),
            device.isTrusted(), device.isRevoked(), device.getLastSeenAt()
        );
    }

    private void revokeEmployeeTemplatesInternal(UUID companyId, UUID employeeId, UUID actorUserId, String reason) {
        for (FaceTemplateEntity ft : templateRepository.findByCompanyIdAndEmployeeIdAndStatus(companyId, employeeId, "ACTIVE")) {
            ft.setStatus("REVOKED");
            ft.setRevokedAt(Instant.now());
            ft.setRevokedBy(actorUserId);
            ft.setRevocationReason(reason);
            templateRepository.save(ft);
        }
    }
}
