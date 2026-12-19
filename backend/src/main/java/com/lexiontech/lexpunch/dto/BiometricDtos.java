package com.lexiontech.lexpunch.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class BiometricDtos {

    public static final String BIOMETRIC_NOTICE_V1 =
        "LexPunch processes your facial geometry solely to generate a non-reversible encrypted mathematical "
        + "biometric template for workplace attendance verification. Raw camera frames are discarded immediately "
        + "after template generation/verification and are never sold or shared externally. You may withdraw "
        + "consent, revoke your template, or use administrator-approved manual attendance at any time.";

    public record ConsentRequest(
        @NotNull Boolean consentGiven,
        @NotBlank String consentVersion,
        UUID deviceId,
        String withdrawalReason
    ) {}

    public record ConsentDto(
        UUID id,
        UUID employeeId,
        String consentVersion,
        boolean consentGiven,
        Instant consentedAt,
        Instant withdrawnAt,
        String noticeText
    ) {}

    public record EnrollFaceRequest(
        @NotEmpty List<String> framesB64,
        String challengeType,
        UUID deviceId
    ) {}

    public record VerifyFaceRequest(
        @NotEmpty List<String> probeFramesB64,
        String challengeType,
        String livenessSessionId
    ) {}

    public record FaceQualityCheckRequest(
        @NotEmpty List<String> framesB64,
        String challengeType
    ) {}

    public record FaceServiceQuality(
        int face_count,
        double detection_confidence,
        int face_width_px,
        int face_height_px,
        double blur_variance,
        double brightness,
        double contrast,
        double frontal_symmetry_score,
        boolean passed,
        List<String> issues,
        Double bbox_x,
        Double bbox_y,
        Double bbox_w,
        Double bbox_h
    ) {
        public FaceServiceQuality(
            int face_count, double detection_confidence, int face_width_px, int face_height_px,
            double blur_variance, double brightness, double contrast, double frontal_symmetry_score,
            boolean passed, List<String> issues
        ) {
            this(face_count, detection_confidence, face_width_px, face_height_px, blur_variance,
                 brightness, contrast, frontal_symmetry_score, passed, issues, null, null, null, null);
        }
    }

    public record FaceServiceLiveness(
        boolean passed,
        double score,
        String method,
        boolean anti_spoof_model_loaded,
        int frames_analyzed,
        List<String> issues
    ) {}

    public record FaceServiceEnrollResponse(
        boolean success,
        String provider,
        String model_version,
        String template_b64,
        int embedding_dim,
        FaceServiceQuality quality,
        FaceServiceLiveness liveness,
        String failure_code,
        String message,
        String compressed_image_b64,
        String compressed_format
    ) {
        public FaceServiceEnrollResponse(
            boolean success, String provider, String model_version, String template_b64,
            int embedding_dim, FaceServiceQuality quality, FaceServiceLiveness liveness,
            String failure_code, String message
        ) {
            this(success, provider, model_version, template_b64, embedding_dim, quality, liveness, failure_code, message, null, null);
        }
    }

    public record FaceServiceVerifyResponse(
        String decision,
        boolean matched,
        double confidence,
        double raw_similarity,
        double threshold_used,
        String provider,
        String model_version,
        FaceServiceQuality quality,
        FaceServiceLiveness liveness,
        String failure_code,
        String message,
        String compressed_image_b64,
        String compressed_format
    ) {
        public FaceServiceVerifyResponse(
            String decision, boolean matched, double confidence, double raw_similarity, double threshold_used,
            String provider, String model_version, FaceServiceQuality quality, FaceServiceLiveness liveness,
            String failure_code, String message
        ) {
            this(decision, matched, confidence, raw_similarity, threshold_used, provider, model_version, quality, liveness, failure_code, message, null, null);
        }
    }

    public record FaceServiceQualityResponse(
        String provider,
        FaceServiceQuality quality,
        FaceServiceLiveness liveness
    ) {}

    public record FaceQualityResultDto(
        int faceCount,
        double detectionConfidence,
        int faceWidthPx,
        int faceHeightPx,
        double blurVariance,
        double brightness,
        double frontalSymmetryScore,
        boolean passed,
        List<String> issues,
        String provider,
        Double bboxX,
        Double bboxY,
        Double bboxW,
        Double bboxH
    ) {}

    public record FaceEnrollmentResultDto(
        UUID templateId,
        String status,
        String provider,
        String modelVersion,
        BigDecimal qualityScore,
        boolean livenessVerified,
        Instant enrolledAt,
        String message
    ) {}

    public record FaceVerificationResultDto(
        String decision,
        boolean matched,
        double confidence,
        boolean livenessPassed,
        double livenessScore,
        String provider,
        String failureCode,
        String message,
        String compressedImageB64,
        String compressedFormat
    ) {
        public FaceVerificationResultDto(
            String decision, boolean matched, double confidence, boolean livenessPassed,
            double livenessScore, String provider, String failureCode, String message
        ) {
            this(decision, matched, confidence, livenessPassed, livenessScore, provider, failureCode, message, null, null);
        }
    }

    public record MediaCaptureItemDto(
        String key,
        String fileName,
        String category,
        String format,
        long sizeBytes,
        Instant capturedAt
    ) {}

    public record CompanyMediaStatsDto(
        String mediaRootFolder,
        String companyFolder,
        String storageFormat,
        long totalImages,
        long totalBytes,
        long employeeFolders
    ) {}

    public record DeviceRegisterRequest(
        @NotBlank String deviceIdentifier,
        @NotBlank String platform,
        String deviceModel,
        String osVersion,
        String appVersion,
        String fcmToken
    ) {}

    public record DeviceDto(
        UUID id,
        String deviceIdentifier,
        String platform,
        String deviceModel,
        String osVersion,
        String appVersion,
        boolean trusted,
        boolean revoked,
        Instant lastSeenAt
    ) {}
}
