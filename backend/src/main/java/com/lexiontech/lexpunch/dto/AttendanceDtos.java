package com.lexiontech.lexpunch.dto;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class AttendanceDtos {

    public record GeofenceRequest(
        @NotNull UUID branchId,
        @NotBlank @Size(max = 140) String name,
        @NotNull @DecimalMin("-90.0") @DecimalMax("90.0") BigDecimal latitude,
        @NotNull @DecimalMin("-180.0") @DecimalMax("180.0") BigDecimal longitude,
        @Min(10) @Max(50000) int radiusMeters,
        @Min(5) @Max(2000) int maxAccuracyMeters,
        boolean strictEnforcement,
        boolean allowExceptionRequest,
        boolean active
    ) {}

    public record GeofenceDto(
        UUID id,
        UUID companyId,
        UUID branchId,
        String branchName,
        String name,
        BigDecimal latitude,
        BigDecimal longitude,
        int radiusMeters,
        int maxAccuracyMeters,
        boolean strictEnforcement,
        boolean allowExceptionRequest,
        boolean active
    ) {}

    public record ShiftRequest(
        UUID branchId,
        @NotBlank @Size(max = 120) String name,
        @NotBlank String shiftType,
        @NotNull LocalTime startTime,
        @NotNull LocalTime endTime,
        boolean overnight,
        @Min(0) @Max(180) int gracePeriodMinutes,
        @Min(30) @Max(720) int halfDayThresholdMinutes,
        @Min(60) @Max(960) int fullDayThresholdMinutes,
        @Min(0) @Max(240) int breakDurationMinutes,
        boolean overtimeEnabled,
        @Min(0) @Max(240) int overtimeThresholdMinutes,
        @NotBlank String weeklyOffDays,
        LocalDate effectiveFrom,
        LocalDate effectiveTo,
        boolean active
    ) {}

    public record ShiftDto(
        UUID id,
        UUID companyId,
        UUID branchId,
        String name,
        String shiftType,
        LocalTime startTime,
        LocalTime endTime,
        boolean overnight,
        int gracePeriodMinutes,
        int halfDayThresholdMinutes,
        int fullDayThresholdMinutes,
        int breakDurationMinutes,
        boolean overtimeEnabled,
        int overtimeThresholdMinutes,
        String weeklyOffDays,
        LocalDate effectiveFrom,
        LocalDate effectiveTo,
        boolean active
    ) {}

    public record AssignShiftRequest(
        @NotNull UUID employeeId,
        @NotNull UUID shiftId,
        @NotNull LocalDate effectiveFrom,
        LocalDate effectiveTo,
        boolean primary
    ) {}

    public record HolidayRequest(
        UUID branchId,
        @NotBlank @Size(max = 140) String name,
        @NotNull LocalDate holidayDate,
        boolean optional
    ) {}

    public record PunchRequest(
        @NotBlank String idempotencyKey,
        @NotEmpty List<String> framesB64,
        @NotNull Double latitude,
        @NotNull Double longitude,
        @NotNull Double gpsAccuracyMeters,
        Boolean mockLocationDetected,
        String deviceIdentifier,
        String challengeType,
        String livenessSessionId,
        String exceptionReason
    ) {}

    public record BreakRequest(
        @NotBlank String idempotencyKey,
        @NotBlank String action, // BREAK_START or BREAK_END
        Double latitude,
        Double longitude,
        Double gpsAccuracyMeters,
        String deviceIdentifier
    ) {}

    public record OfflinePunchItem(
        @NotBlank String idempotencyKey,
        @NotBlank String punchType, // CHECK_IN, CHECK_OUT, BREAK_START, BREAK_END
        @NotNull Instant clientCapturedAt,
        @NotNull Double latitude,
        @NotNull Double longitude,
        @NotNull Double gpsAccuracyMeters,
        Boolean mockLocationDetected,
        String deviceIdentifier,
        List<String> framesB64,
        String notes
    ) {}

    public record OfflineSyncRequest(
        @NotEmpty List<OfflinePunchItem> items
    ) {}

    public record ManualAttendanceRequest(
        @NotBlank String punchType,
        @NotNull Instant requestedTimestamp,
        @NotBlank String reason,
        String failureContext,
        Double latitude,
        Double longitude
    ) {}

    public record ExceptionReviewRequest(
        @NotBlank String decision, // APPROVED or REJECTED
        String remarks
    ) {}

    public record AttendanceCorrectionRequest(
        String status,
        Instant firstCheckInAt,
        Instant lastCheckOutAt,
        Integer totalBreakMinutes,
        @NotBlank String reason
    ) {}

    public record PunchResponseDto(
        UUID punchId,
        UUID attendanceId,
        String punchType,
        String approvalStatus,
        String currentPunchState,
        Instant serverTimestamp,
        String localTimestamp,
        boolean faceVerified,
        Double faceConfidence,
        boolean livenessPassed,
        boolean geofencePassed,
        Double distanceMeters,
        boolean exceptionCreated,
        String message
    ) {}

    public record OfflineSyncItemResult(
        String idempotencyKey,
        String syncStatus, // SYNCED, UNDER_REVIEW, REJECTED, DUPLICATE
        String message,
        UUID punchId
    ) {}

    public record EmployeeAttendanceDashboardDto(
        UUID employeeId,
        String employeeCode,
        String employeeName,
        String companyName,
        String companyTimezone,
        String branchName,
        LocalDate todayDate,
        ShiftDto assignedShift,
        String currentStatus,
        String currentPunchState,
        Instant checkInTime,
        Instant checkOutTime,
        int totalWorkMinutes,
        int totalBreakMinutes,
        int lateMinutes,
        int overtimeMinutes,
        long monthlyPresentDays,
        long monthlyAbsentDays,
        long monthlyLateCount,
        String nextRecommendedAction
    ) {}

    public record AttendanceSummaryDto(
        UUID id,
        UUID employeeId,
        String employeeCode,
        String employeeName,
        String branchName,
        String departmentName,
        LocalDate attendanceDate,
        String status,
        String currentPunchState,
        Instant firstCheckInAt,
        Instant lastCheckOutAt,
        int totalWorkMinutes,
        int totalBreakMinutes,
        int lateMinutes,
        int earlyDepartureMinutes,
        int overtimeMinutes,
        boolean manualCorrected,
        String correctionReason
    ) {}

    public record AttendancePunchDto(
        UUID id,
        UUID employeeId,
        String employeeName,
        String punchType,
        Instant serverTimestamp,
        Instant clientCapturedAt,
        boolean offlineSync,
        Integer offlineDelaySeconds,
        String verificationMethod,
        boolean faceVerified,
        BigDecimal faceConfidence,
        boolean livenessPassed,
        BigDecimal latitude,
        BigDecimal longitude,
        BigDecimal gpsAccuracyMeters,
        BigDecimal distanceFromGeofenceMeters,
        boolean geofencePassed,
        boolean mockLocationDetected,
        Map<String, Object> suspiciousFlags,
        String approvalStatus,
        String rejectionReason
    ) {}

    public record AttendanceExceptionDto(
        UUID id,
        UUID employeeId,
        String employeeName,
        String employeeCode,
        UUID attendanceId,
        UUID punchId,
        String exceptionType,
        String requestedPunchType,
        Instant requestedTimestamp,
        String reason,
        Map<String, Object> evidenceMetadata,
        String status,
        UUID reviewedBy,
        Instant reviewedAt,
        String reviewerRemarks,
        Instant createdAt
    ) {}
}
