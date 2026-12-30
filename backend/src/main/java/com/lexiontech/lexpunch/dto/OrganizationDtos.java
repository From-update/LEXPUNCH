package com.lexiontech.lexpunch.dto;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public final class OrganizationDtos {

    public record CreateCompanyRequest(
        @NotBlank @Size(max = 160) String name,
        @NotBlank @Pattern(regexp = "^[a-z0-9-]+$") String slug,
        String legalName,
        String industry,
        @NotBlank @Email String email,
        String phone,
        String website,
        String address,
        String timezone,
        @NotBlank @Email String adminEmail,
        @NotBlank @Size(min = 8, max = 128) String adminPassword,
        @NotBlank String adminFullName
    ) {}

    public record UpdateCompanyRequest(
        @NotBlank @Size(max = 160) String name,
        String legalName,
        String industry,
        @NotBlank @Email String email,
        String phone,
        String website,
        String address,
        String timezone,
        Boolean geofenceEnabled,
        Boolean allowGeofenceException,
        Boolean requireFaceLiveness,
        @DecimalMin("0.30") @DecimalMax("0.98") BigDecimal faceMatchThreshold,
        @DecimalMin("0.50") @DecimalMax("0.95") BigDecimal faceDetectionThreshold,
        @Min(7) @Max(3650) Integer biometricRetentionDays
    ) {}

    public record FaceAccuracyRequest(
        @NotNull @DecimalMin("0.50") @DecimalMax("0.95") BigDecimal faceDetectionThreshold,
        @NotNull @DecimalMin("0.30") @DecimalMax("0.98") BigDecimal faceMatchThreshold
    ) {}

    public record CompanyStatusRequest(@NotBlank String status) {}

    public record CompanyAdminPasswordRequest(
        @NotBlank @Size(min = 8, max = 128) String newPassword,
        @Email String adminEmail
    ) {}

    public record CompanyEmployeeLimitRequest(
        @Min(1) @Max(100000) Integer maxEmployees
    ) {}

    public record PageAccessUpdateRequest(
        @NotEmpty List<String> enabledPages
    ) {}

    public record PageCatalogItem(
        String key,
        String label,
        String description
    ) {}

    public record CompanyDto(
        UUID id,
        String name,
        String slug,
        String legalName,
        String industry,
        String email,
        String phone,
        String website,
        String address,
        String timezone,
        String currency,
        String status,
        boolean geofenceEnabled,
        boolean allowGeofenceException,
        boolean requireFaceLiveness,
        BigDecimal faceMatchThreshold,
        BigDecimal faceDetectionThreshold,
        int biometricRetentionDays,
        List<String> enabledPages,
        boolean pfEnabled,
        boolean esiEnabled,
        BigDecimal pfEmployeeRate,
        BigDecimal pfEmployerRate,
        BigDecimal esiEmployeeRate,
        BigDecimal esiEmployerRate,
        BigDecimal basicSalaryPct,
        String adminEmail,
        String adminFullName,
        Integer maxEmployeesLimit,
        Integer maxEmployeesOverride,
        String subscriptionPlanName,
        long activeEmployees,
        Instant createdAt
    ) {}

    public record BranchRequest(
        @NotBlank @Size(max = 140) String name,
        @NotBlank @Size(max = 40) String code,
        String address,
        String city,
        String state,
        String country,
        String postalCode,
        String timezone,
        BigDecimal latitude,
        BigDecimal longitude,
        boolean headquarters,
        boolean active
    ) {}

    public record BranchDto(
        UUID id,
        UUID companyId,
        String name,
        String code,
        String address,
        String city,
        String state,
        String country,
        String postalCode,
        String timezone,
        BigDecimal latitude,
        BigDecimal longitude,
        boolean headquarters,
        boolean active
    ) {}

    public record DepartmentRequest(
        UUID branchId,
        @NotBlank @Size(max = 140) String name,
        @NotBlank @Size(max = 40) String code,
        String description,
        UUID managerEmployeeId,
        boolean active
    ) {}

    public record DepartmentDto(
        UUID id,
        UUID companyId,
        UUID branchId,
        String name,
        String code,
        String description,
        UUID managerEmployeeId,
        boolean active
    ) {}

    public record CreateEmployeeRequest(
        @NotBlank @Size(max = 50) String employeeCode,
        @NotBlank @Size(max = 80) String firstName,
        @NotBlank @Size(max = 80) String lastName,
        @NotBlank @Email String workEmail,
        @NotBlank @Size(min = 8, max = 128) String initialPassword,
        String phone,
        String designation,
        String employmentType,
        @NotNull LocalDate joiningDate,
        UUID branchId,
        UUID departmentId,
        UUID reportingManagerId,
        String roleName,
        Boolean manualAttendanceAllowed,
        @DecimalMin("0.00") BigDecimal annualCtcInr,
        Boolean pfApplicable,
        Boolean esiApplicable,
        @Size(max = 5_000_000) String facePhotoB64,
        @Size(max = 10) List<String> faceFramesB64,
        Boolean biometricConsentConfirmed
    ) {}

    public record UpdateEmployeeRequest(
        @NotBlank @Size(max = 80) String firstName,
        @NotBlank @Size(max = 80) String lastName,
        String phone,
        String designation,
        String employmentType,
        UUID branchId,
        UUID departmentId,
        UUID reportingManagerId,
        String status,
        String roleName,
        Boolean manualAttendanceAllowed,
        @Size(min = 8, max = 128) String newPassword,
        @DecimalMin("0.00") BigDecimal annualCtcInr,
        Boolean pfApplicable,
        Boolean esiApplicable,
        @Size(max = 5_000_000) String facePhotoB64,
        @Size(max = 10) List<String> faceFramesB64,
        Boolean biometricConsentConfirmed
    ) {}

    public record UpdateOwnProfileRequest(
        String phone
    ) {}

    public record EmployeeDto(
        UUID id,
        UUID companyId,
        UUID userId,
        UUID branchId,
        String branchName,
        UUID departmentId,
        String departmentName,
        String employeeCode,
        String firstName,
        String lastName,
        String fullName,
        String workEmail,
        String phone,
        String designation,
        String employmentType,
        LocalDate joiningDate,
        UUID reportingManagerId,
        String status,
        String faceEnrollmentStatus,
        Instant faceEnrolledAt,
        boolean manualAttendanceAllowed,
        BigDecimal annualCtcInr,
        boolean pfApplicable,
        boolean esiApplicable,
        String roleName,
        boolean hasPhoto,
        Instant createdAt
    ) {}
}
