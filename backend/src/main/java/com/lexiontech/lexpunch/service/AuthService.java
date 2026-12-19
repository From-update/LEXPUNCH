package com.lexiontech.lexpunch.service;

import com.lexiontech.lexpunch.common.ApiException;
import com.lexiontech.lexpunch.common.BusinessRuleException;
import com.lexiontech.lexpunch.config.AppProperties;
import com.lexiontech.lexpunch.domain.*;
import com.lexiontech.lexpunch.dto.AuthDtos.*;
import com.lexiontech.lexpunch.repository.*;
import com.lexiontech.lexpunch.security.JwtService;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.*;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final EmployeeRepository employeeRepository;
    private final CompanyRepository companyRepository;
    private final BranchRepository branchRepository;
    private final DepartmentRepository departmentRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordResetTokenRepository passwordResetTokenRepository;
    private final JwtService jwtService;
    private final PasswordEncoder passwordEncoder;
    private final AppProperties properties;
    private final AuditService auditService;
    private final SecureRandom secureRandom = new SecureRandom();

    public AuthService(
        UserRepository userRepository,
        EmployeeRepository employeeRepository,
        CompanyRepository companyRepository,
        BranchRepository branchRepository,
        DepartmentRepository departmentRepository,
        RefreshTokenRepository refreshTokenRepository,
        PasswordResetTokenRepository passwordResetTokenRepository,
        JwtService jwtService,
        PasswordEncoder passwordEncoder,
        AppProperties properties,
        AuditService auditService
    ) {
        this.userRepository = userRepository;
        this.employeeRepository = employeeRepository;
        this.companyRepository = companyRepository;
        this.branchRepository = branchRepository;
        this.departmentRepository = departmentRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.passwordResetTokenRepository = passwordResetTokenRepository;
        this.jwtService = jwtService;
        this.passwordEncoder = passwordEncoder;
        this.properties = properties;
        this.auditService = auditService;
    }

    @Transactional(noRollbackFor = ApiException.class)
    public AuthTokenResponse login(LoginRequest req) {
        UserEntity user = userRepository.findByEmailIgnoreCaseAndDeletedAtIsNull(req.email().trim())
            .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", "Invalid email or password."));

        if ("SUSPENDED".equals(user.getStatus()) || "LOCKED".equals(user.getStatus())) {
            if (user.getLockedUntil() != null && user.getLockedUntil().isAfter(Instant.now())) {
                throw new ApiException(HttpStatus.FORBIDDEN, "ACCOUNT_LOCKED", "Account is temporarily locked. Try again later.");
            }
            if ("SUSPENDED".equals(user.getStatus())) {
                throw new ApiException(HttpStatus.FORBIDDEN, "ACCOUNT_INACTIVE", "Your account has been suspended.");
            }
        }

        if (!passwordEncoder.matches(req.password(), user.getPasswordHash())) {
            int attempts = user.getFailedLoginAttempts() + 1;
            user.setFailedLoginAttempts(attempts);
            if (attempts >= 5) {
                user.setStatus("LOCKED");
                user.setLockedUntil(Instant.now().plusSeconds(900));
            }
            userRepository.save(user);
            throw new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", "Invalid email or password.");
        }

        if (user.getCompanyId() != null) {
            CompanyEntity company = companyRepository.findByIdAndDeletedAtIsNull(user.getCompanyId())
                .orElseThrow(() -> new ApiException(HttpStatus.FORBIDDEN, "COMPANY_INACTIVE", "Company account not found."));
            if (!"ACTIVE".equals(company.getStatus()) && !"TRIAL".equals(company.getStatus())) {
                throw new ApiException(HttpStatus.FORBIDDEN, "COMPANY_SUSPENDED", "Company account is suspended.");
            }
        }

        user.setFailedLoginAttempts(0);
        user.setLockedUntil(null);
        if ("LOCKED".equals(user.getStatus())) {
            user.setStatus("ACTIVE");
        }
        user.setLastLoginAt(Instant.now());
        userRepository.save(user);

        AuthTokenResponse response = issueTokenPair(user);
        auditService.record(user.getCompanyId(), "USER_LOGIN", "USER", user.getId(), null, Map.of("email", user.getEmail()), "Successful login");
        return response;
    }

    @Transactional
    public AuthTokenResponse refresh(RefreshRequest req) {
        String hash = sha256Hex(req.refreshToken());
        RefreshTokenEntity stored = refreshTokenRepository.findByTokenHashAndRevokedAtIsNull(hash)
            .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_REFRESH_TOKEN", "Refresh token is invalid or revoked."));

        if (stored.getExpiresAt().isBefore(Instant.now())) {
            stored.setRevokedAt(Instant.now());
            refreshTokenRepository.save(stored);
            throw new ApiException(HttpStatus.UNAUTHORIZED, "REFRESH_TOKEN_EXPIRED", "Session expired. Please log in again.");
        }

        stored.setRevokedAt(Instant.now());
        refreshTokenRepository.save(stored);

        UserEntity user = userRepository.findByIdAndDeletedAtIsNull(stored.getUserId())
            .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "USER_NOT_FOUND", "User account no longer exists."));
        if (!"ACTIVE".equals(user.getStatus())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "ACCOUNT_INACTIVE", "User account is not active.");
        }

        return issueTokenPair(user);
    }

    @Transactional
    public void logout(UUID userId, String refreshToken) {
        if (refreshToken != null && !refreshToken.isBlank()) {
            refreshTokenRepository.findByTokenHashAndRevokedAtIsNull(sha256Hex(refreshToken))
                .ifPresent(rt -> {
                    rt.setRevokedAt(Instant.now());
                    refreshTokenRepository.save(rt);
                });
        } else if (userId != null) {
            for (RefreshTokenEntity rt : refreshTokenRepository.findByUserIdAndRevokedAtIsNull(userId)) {
                rt.setRevokedAt(Instant.now());
                refreshTokenRepository.save(rt);
            }
        }
    }

    @Transactional
    public Map<String, Object> forgotPassword(ForgotPasswordRequest req) {
        Optional<UserEntity> userOpt = userRepository.findByEmailIgnoreCaseAndDeletedAtIsNull(req.email().trim());
        if (userOpt.isPresent()) {
            UserEntity user = userOpt.get();
            String rawToken = generateOpaqueToken();
            PasswordResetTokenEntity prt = new PasswordResetTokenEntity();
            prt.setUserId(user.getId());
            prt.setTokenHash(sha256Hex(rawToken));
            prt.setExpiresAt(Instant.now().plusSeconds(1800));
            passwordResetTokenRepository.save(prt);

            auditService.record(user.getCompanyId(), "PASSWORD_RESET_REQUESTED", "USER", user.getId(), null, null, "Password reset token issued");
            // Never return reset tokens in production responses; email gateway hook dispatches it.
        }
        return Map.of("message", "If an account exists for this email, password reset instructions have been sent.");
    }

    @Transactional
    public void resetPassword(ResetPasswordRequest req) {
        PasswordResetTokenEntity prt = passwordResetTokenRepository.findByTokenHashAndUsedAtIsNull(sha256Hex(req.token()))
            .orElseThrow(() -> new BusinessRuleException(HttpStatus.BAD_REQUEST, "INVALID_RESET_TOKEN", "Reset token is invalid or already used."));

        if (prt.getExpiresAt().isBefore(Instant.now())) {
            throw new BusinessRuleException(HttpStatus.BAD_REQUEST, "RESET_TOKEN_EXPIRED", "Reset token has expired.");
        }

        UserEntity user = userRepository.findByIdAndDeletedAtIsNull(prt.getUserId())
            .orElseThrow(() -> new BusinessRuleException(HttpStatus.NOT_FOUND, "USER_NOT_FOUND", "User not found."));

        user.setPasswordHash(passwordEncoder.encode(req.newPassword()));
        user.setPasswordChangedAt(Instant.now());
        user.setFailedLoginAttempts(0);
        user.setLockedUntil(null);
        userRepository.save(user);

        prt.setUsedAt(Instant.now());
        passwordResetTokenRepository.save(prt);

        // Revoke all active refresh sessions after password reset
        for (RefreshTokenEntity rt : refreshTokenRepository.findByUserIdAndRevokedAtIsNull(user.getId())) {
            rt.setRevokedAt(Instant.now());
            refreshTokenRepository.save(rt);
        }

        auditService.record(user.getCompanyId(), "PASSWORD_RESET_COMPLETED", "USER", user.getId(), null, null, "Password changed via reset token");
    }

    @Transactional(readOnly = true)
    public UserProfileDto getProfile(UUID userId) {
        UserEntity user = userRepository.findByIdAndDeletedAtIsNull(userId)
            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "USER_NOT_FOUND", "User not found."));
        return buildUserProfile(user);
    }

    private AuthTokenResponse issueTokenPair(UserEntity user) {
        UserProfileDto profile = buildUserProfile(user);
        String accessToken = jwtService.generateAccessToken(
            user.getId(),
            user.getCompanyId(),
            profile.employeeId(),
            user.getEmail(),
            user.isPlatformAdmin(),
            profile.roles(),
            profile.permissions()
        );

        String rawRefresh = generateOpaqueToken();
        RefreshTokenEntity refreshEntity = new RefreshTokenEntity();
        refreshEntity.setUserId(user.getId());
        refreshEntity.setTokenHash(sha256Hex(rawRefresh));
        refreshEntity.setExpiresAt(Instant.now().plusSeconds(properties.jwt().refreshExpirySeconds()));
        refreshTokenRepository.save(refreshEntity);

        return new AuthTokenResponse(accessToken, rawRefresh, properties.jwt().accessExpirySeconds(), profile);
    }

    private UserProfileDto buildUserProfile(UserEntity user) {
        Set<String> roles = new LinkedHashSet<>(userRepository.findRoleNamesByUserId(user.getId()));
        Set<String> permissions = new LinkedHashSet<>(userRepository.findPermissionCodesByUserId(user.getId()));

        String companyName = null;
        String companyTimezone = "Asia/Kolkata";
        List<String> enabledPages = CompanyEntity.ALL_TENANT_PAGES;
        if (user.getCompanyId() != null) {
            Optional<CompanyEntity> comp = companyRepository.findByIdAndDeletedAtIsNull(user.getCompanyId());
            if (comp.isPresent()) {
                companyName = comp.get().getName();
                companyTimezone = comp.get().getTimezone();
                if (!user.isPlatformAdmin()) {
                    enabledPages = List.copyOf(comp.get().getEnabledPages());
                }
            }
        }

        EmployeeEntity emp = employeeRepository.findByUserIdAndDeletedAtIsNull(user.getId()).orElse(null);
        String branchName = null;
        String departmentName = null;
        if (emp != null) {
            if (emp.getBranchId() != null) {
                branchName = branchRepository.findByIdAndCompanyIdAndDeletedAtIsNull(emp.getBranchId(), emp.getCompanyId())
                    .map(BranchEntity::getName).orElse(null);
            }
            if (emp.getDepartmentId() != null) {
                departmentName = departmentRepository.findByIdAndCompanyIdAndDeletedAtIsNull(emp.getDepartmentId(), emp.getCompanyId())
                    .map(DepartmentEntity::getName).orElse(null);
            }
        }

        return new UserProfileDto(
            user.getId(),
            user.getCompanyId(),
            companyName,
            companyTimezone,
            emp != null ? emp.getId() : null,
            emp != null ? emp.getEmployeeCode() : null,
            user.getFullName(),
            user.getEmail(),
            user.getPhone(),
            branchName,
            departmentName,
            emp != null ? emp.getFaceEnrollmentStatus() : "NOT_ENROLLED",
            user.isPlatformAdmin(),
            roles,
            permissions,
            enabledPages
        );
    }

    private String generateOpaqueToken() {
        byte[] bytes = new byte[48];
        secureRandom.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    public static String sha256Hex(String raw) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(raw.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(digest.length * 2);
            for (byte b : digest) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (Exception ex) {
            throw new IllegalStateException("SHA-256 failure", ex);
        }
    }
}
