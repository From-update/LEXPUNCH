package com.lexiontech.lexpunch.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.Set;
import java.util.UUID;

public final class AuthDtos {

    public record LoginRequest(
        @NotBlank @Email String email,
        @NotBlank String password,
        String deviceIdentifier,
        String platform
    ) {}

    public record RefreshRequest(@NotBlank String refreshToken) {}

    public record LogoutRequest(String refreshToken) {}

    public record ForgotPasswordRequest(@NotBlank @Email String email) {}

    public record ResetPasswordRequest(
        @NotBlank String token,
        @NotBlank @Size(min = 8, max = 128) String newPassword
    ) {}

    public record UserProfileDto(
        UUID userId,
        UUID companyId,
        String companyName,
        String companyTimezone,
        UUID employeeId,
        String employeeCode,
        String fullName,
        String email,
        String phone,
        String branchName,
        String departmentName,
        String faceEnrollmentStatus,
        boolean platformAdmin,
        Set<String> roles,
        Set<String> permissions,
        List<String> enabledPages
    ) {}

    public record AuthTokenResponse(
        String accessToken,
        String refreshToken,
        long expiresInSeconds,
        UserProfileDto user
    ) {}
}
