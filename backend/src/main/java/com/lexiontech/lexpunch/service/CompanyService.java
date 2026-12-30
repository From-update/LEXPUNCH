package com.lexiontech.lexpunch.service;

import com.lexiontech.lexpunch.common.BusinessRuleException;
import com.lexiontech.lexpunch.common.PageResponse;
import com.lexiontech.lexpunch.common.ResourceNotFoundException;
import com.lexiontech.lexpunch.domain.*;
import com.lexiontech.lexpunch.dto.OrganizationDtos.*;
import com.lexiontech.lexpunch.repository.*;
import com.lexiontech.lexpunch.security.TenantGuard;
import org.springframework.data.domain.Pageable;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class CompanyService {

    private final CompanyRepository companyRepository;
    private final BranchRepository branchRepository;
    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final UserRoleRepository userRoleRepository;
    private final EmployeeRepository employeeRepository;
    private final LeaveTypeRepository leaveTypeRepository;
    private final ShiftRepository shiftRepository;
    private final SubscriptionPlanRepository planRepository;
    private final SubscriptionRepository subscriptionRepository;
    private final PasswordEncoder passwordEncoder;
    private final RefreshTokenRepository refreshTokenRepository;
    private final TenantGuard tenantGuard;
    private final AuditService auditService;

    public CompanyService(
        CompanyRepository companyRepository,
        BranchRepository branchRepository,
        UserRepository userRepository,
        RoleRepository roleRepository,
        UserRoleRepository userRoleRepository,
        EmployeeRepository employeeRepository,
        LeaveTypeRepository leaveTypeRepository,
        ShiftRepository shiftRepository,
        SubscriptionPlanRepository planRepository,
        SubscriptionRepository subscriptionRepository,
        PasswordEncoder passwordEncoder,
        RefreshTokenRepository refreshTokenRepository,
        TenantGuard tenantGuard,
        AuditService auditService
    ) {
        this.companyRepository = companyRepository;
        this.branchRepository = branchRepository;
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.userRoleRepository = userRoleRepository;
        this.employeeRepository = employeeRepository;
        this.leaveTypeRepository = leaveTypeRepository;
        this.shiftRepository = shiftRepository;
        this.planRepository = planRepository;
        this.subscriptionRepository = subscriptionRepository;
        this.passwordEncoder = passwordEncoder;
        this.refreshTokenRepository = refreshTokenRepository;
        this.tenantGuard = tenantGuard;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public PageResponse<CompanyDto> listCompanies(Pageable pageable) {
        return PageResponse.from(companyRepository.findByDeletedAtIsNull(pageable).map(this::toDto));
    }

    @Transactional(readOnly = true)
    public CompanyDto getCompany(UUID id) {
        UUID scopedId = tenantGuard.resolveScopedCompanyId(id);
        CompanyEntity c = companyRepository.findByIdAndDeletedAtIsNull(scopedId)
            .orElseThrow(() -> new ResourceNotFoundException("Company not found."));
        return toDto(c);
    }

    @Transactional
    public CompanyDto createCompany(CreateCompanyRequest req) {
        if (companyRepository.existsBySlug(req.slug().toLowerCase())) {
            throw new BusinessRuleException("COMPANY_SLUG_EXISTS", "Company slug is already taken.");
        }
        if (userRepository.existsByEmailIgnoreCase(req.adminEmail().trim())) {
            throw new BusinessRuleException("ADMIN_EMAIL_EXISTS", "Admin email is already registered.");
        }

        CompanyEntity c = new CompanyEntity();
        c.setName(req.name().trim());
        c.setSlug(req.slug().toLowerCase().trim());
        c.setLegalName(req.legalName());
        c.setIndustry(req.industry());
        c.setEmail(req.email().trim());
        c.setPhone(req.phone());
        c.setWebsite(req.website());
        c.setAddress(req.address());
        c.setTimezone(req.timezone() != null && !req.timezone().isBlank() ? req.timezone() : "Asia/Kolkata");
        c.setStatus("ACTIVE");
        c = companyRepository.save(c);

        // Default HQ branch
        BranchEntity hq = new BranchEntity();
        hq.setCompanyId(c.getId());
        hq.setName("Headquarters");
        hq.setCode("HQ");
        hq.setAddress(req.address());
        hq.setTimezone(c.getTimezone());
        hq.setHeadquarters(true);
        branchRepository.save(hq);

        // Default leave types
        seedDefaultLeaveTypes(c.getId());

        // Default General Shift (09:00 - 18:00)
        ShiftEntity genShift = new ShiftEntity();
        genShift.setCompanyId(c.getId());
        genShift.setBranchId(hq.getId());
        genShift.setName("General Shift");
        genShift.setShiftType("GENERAL");
        genShift.setStartTime(LocalTime.of(9, 0));
        genShift.setEndTime(LocalTime.of(18, 0));
        genShift.setGracePeriodMinutes(15);
        genShift.setBreakDurationMinutes(60);
        shiftRepository.save(genShift);

        // Initial 14-day Trial on Starter plan
        final UUID createdCompanyId = c.getId();
        planRepository.findByCodeIgnoreCase("STARTER").ifPresent(plan -> {
            SubscriptionEntity sub = new SubscriptionEntity();
            sub.setCompanyId(createdCompanyId);
            sub.setPlanId(plan.getId());
            sub.setStatus("TRIAL");
            sub.setQuotedAmountInr(plan.getMonthlyPriceInr());
            Instant now = Instant.now();
            sub.setCurrentPeriodStart(now);
            sub.setCurrentPeriodEnd(now.plus(14, ChronoUnit.DAYS));
            subscriptionRepository.save(sub);
        });

        // Create Company Admin user
        UserEntity admin = new UserEntity();
        admin.setCompanyId(c.getId());
        admin.setEmail(req.adminEmail().trim().toLowerCase());
        admin.setPasswordHash(passwordEncoder.encode(req.adminPassword()));
        admin.setFullName(req.adminFullName().trim());
        admin.setPhone(req.phone());
        admin.setStatus("ACTIVE");
        admin = userRepository.save(admin);

        RoleEntity adminRole = roleRepository.findByName("COMPANY_ADMIN")
            .orElseThrow(() -> new IllegalStateException("COMPANY_ADMIN role missing"));
        UserRoleEntity ur = new UserRoleEntity();
        ur.setUserId(admin.getId());
        ur.setRoleId(adminRole.getId());
        ur.setCompanyId(c.getId());
        userRoleRepository.save(ur);

        auditService.record(c.getId(), "COMPANY_CREATED", "COMPANY", c.getId(), null, Map.of("name", c.getName(), "slug", c.getSlug()), "Company onboarded");
        return toDto(c);
    }

    @Transactional
    public CompanyDto updateCompany(UUID id, UpdateCompanyRequest req) {
        UUID scopedId = tenantGuard.resolveScopedCompanyId(id);
        CompanyEntity c = companyRepository.findByIdAndDeletedAtIsNull(scopedId)
            .orElseThrow(() -> new ResourceNotFoundException("Company not found."));

        c.setName(req.name().trim());
        c.setLegalName(req.legalName());
        c.setIndustry(req.industry());
        c.setEmail(req.email().trim());
        c.setPhone(req.phone());
        c.setWebsite(req.website());
        c.setAddress(req.address());
        if (req.timezone() != null && !req.timezone().isBlank()) c.setTimezone(req.timezone());
        if (req.geofenceEnabled() != null) c.setGeofenceEnabled(req.geofenceEnabled());
        if (req.allowGeofenceException() != null) c.setAllowGeofenceException(req.allowGeofenceException());
        if (req.requireFaceLiveness() != null) c.setRequireFaceLiveness(req.requireFaceLiveness());
        if (req.faceMatchThreshold() != null) c.setFaceMatchThreshold(req.faceMatchThreshold());
        if (req.faceDetectionThreshold() != null) c.setFaceDetectionThreshold(req.faceDetectionThreshold());
        if (req.biometricRetentionDays() != null) c.setBiometricRetentionDays(req.biometricRetentionDays());

        c = companyRepository.save(c);
        auditService.record(c.getId(), "COMPANY_UPDATED", "COMPANY", c.getId(), null, Map.of("name", c.getName()), "Company settings updated");
        return toDto(c);
    }

    @Transactional
    public CompanyDto updateFaceAccuracy(UUID companyId, FaceAccuracyRequest req) {
        CompanyEntity c = companyRepository.findByIdAndDeletedAtIsNull(companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Company not found."));
        c.setFaceDetectionThreshold(req.faceDetectionThreshold());
        c.setFaceMatchThreshold(req.faceMatchThreshold());
        c = companyRepository.save(c);
        auditService.record(
            c.getId(),
            "COMPANY_FACE_ACCURACY_UPDATED",
            "COMPANY",
            c.getId(),
            null,
            Map.of(
                "faceDetectionThreshold", c.getFaceDetectionThreshold().toString(),
                "faceMatchThreshold", c.getFaceMatchThreshold().toString()
            ),
            "Face detection & match accuracy updated"
        );
        return toDto(c);
    }

    @Transactional
    public CompanyDto updateStatus(UUID id, String status) {
        CompanyEntity c = companyRepository.findByIdAndDeletedAtIsNull(id)
            .orElseThrow(() -> new ResourceNotFoundException("Company not found."));
        String prev = c.getStatus();
        String next = status.toUpperCase();
        if (!List.of("ACTIVE", "SUSPENDED", "TRIAL", "CANCELLED").contains(next)) {
            throw new BusinessRuleException("INVALID_STATUS", "Unsupported company status: " + status);
        }
        c.setStatus(next);
        c = companyRepository.save(c);
        auditService.record(c.getId(), "COMPANY_STATUS_CHANGED", "COMPANY", c.getId(), Map.of("status", prev), Map.of("status", next), "Super Admin status change");
        return toDto(c);
    }

    /**
     * Resets the password of the company's primary (or specified) COMPANY_ADMIN user,
     * unlocks any failed-login lockout, and revokes active refresh tokens.
     */
    @Transactional
    public CompanyDto updateCompanyAdminPassword(UUID companyId, CompanyAdminPasswordRequest req) {
        CompanyEntity c = companyRepository.findByIdAndDeletedAtIsNull(companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Company not found."));

        List<UserEntity> admins = userRepository.findCompanyAdminsByCompanyId(companyId);
        if (admins.isEmpty()) {
            throw new ResourceNotFoundException("No active Company Admin account found for this company.");
        }

        UserEntity targetAdmin = admins.get(0);
        if (req.adminEmail() != null && !req.adminEmail().isBlank()) {
            String requestedEmail = req.adminEmail().trim().toLowerCase();
            targetAdmin = admins.stream()
                .filter(a -> requestedEmail.equalsIgnoreCase(a.getEmail()))
                .findFirst()
                .orElseThrow(() -> new ResourceNotFoundException("Company Admin account not found: " + requestedEmail));
        }

        targetAdmin.setPasswordHash(passwordEncoder.encode(req.newPassword()));
        targetAdmin.setFailedLoginAttempts(0);
        targetAdmin.setLockedUntil(null);
        if ("LOCKED".equals(targetAdmin.getStatus())) {
            targetAdmin.setStatus("ACTIVE");
        }
        userRepository.save(targetAdmin);

        Instant now = Instant.now();
        for (RefreshTokenEntity rt : refreshTokenRepository.findByUserIdAndRevokedAtIsNull(targetAdmin.getId())) {
            rt.setRevokedAt(now);
            refreshTokenRepository.save(rt);
        }

        auditService.record(
            c.getId(),
            "COMPANY_ADMIN_PASSWORD_CHANGED",
            "USER",
            targetAdmin.getId(),
            null,
            Map.of("adminEmail", targetAdmin.getEmail()),
            "Super Admin altered company admin password"
        );
        return toDto(c);
    }

    /**
     * Sets or clears a Super Admin override on the company's maximum active employee seat limit.
     */
    @Transactional
    public CompanyDto updateCompanyEmployeeLimit(UUID companyId, CompanyEmployeeLimitRequest req) {
        CompanyEntity c = companyRepository.findByIdAndDeletedAtIsNull(companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Company not found."));

        Integer previous = c.getMaxEmployeesOverride();
        Integer next = req.maxEmployees();
        c.setMaxEmployeesOverride(next);
        c = companyRepository.save(c);

        auditService.record(
            c.getId(),
            "COMPANY_EMPLOYEE_LIMIT_UPDATED",
            "COMPANY",
            c.getId(),
            Map.of("maxEmployeesOverride", previous != null ? previous.toString() : "PLAN_DEFAULT"),
            Map.of("maxEmployeesOverride", next != null ? next.toString() : "PLAN_DEFAULT"),
            "Super Admin updated company employee seat limit"
        );
        return toDto(c);
    }

    public List<PageCatalogItem> getPagesCatalog() {
        return List.of(
            new PageCatalogItem("overview", "Overview", "Executive attendance KPIs, live headcount & trends"),
            new PageCatalogItem("branches", "Branches", "Office branches and locations"),
            new PageCatalogItem("departments", "Departments", "Organizational departments and leads"),
            new PageCatalogItem("employees", "Employees", "Workforce directory, biometric capture & onboarding"),
            new PageCatalogItem("attendance", "Attendance", "Daily punch logs, anomalies & corrections"),
            new PageCatalogItem("shifts", "Shifts", "Shift schedules, grace rules & employee assignment"),
            new PageCatalogItem("leaves", "Leave Management", "Leave applications, approvals & leave types"),
            new PageCatalogItem("payroll", "Payroll (CTC / PF / ESI)", "Monthly salary calculation, PF/ESI deductions & Excel export"),
            new PageCatalogItem("geofences", "Geofences", "GPS perimeter zones & exception rules"),
            new PageCatalogItem("reports", "Reports", "Monthly analytics, Excel & PDF reports"),
            new PageCatalogItem("subscriptions", "Subscriptions", "Plan billing, invoice history & active seats"),
            new PageCatalogItem("notifications", "Notifications", "System alerts and team notices"),
            new PageCatalogItem("settings", "Settings", "Company profile, geofence & biometric thresholds"),
            new PageCatalogItem("audit_logs", "Audit Logs", "Immutable administrative & security trail")
        );
    }

    @Transactional
    public CompanyDto updatePageAccess(UUID id, PageAccessUpdateRequest req) {
        CompanyEntity c = companyRepository.findByIdAndDeletedAtIsNull(id)
            .orElseThrow(() -> new ResourceNotFoundException("Company not found."));

        List<String> requested = req.enabledPages().stream()
            .filter(p -> p != null && !p.isBlank())
            .map(p -> p.trim().toLowerCase())
            .distinct()
            .toList();

        List<String> invalid = requested.stream()
            .filter(p -> !CompanyEntity.ALL_TENANT_PAGES.contains(p))
            .toList();
        if (!invalid.isEmpty()) {
            throw new BusinessRuleException("INVALID_PAGE_KEYS", "Unsupported page keys: " + String.join(", ", invalid));
        }

        List<String> ordered = CompanyEntity.ALL_TENANT_PAGES.stream()
            .filter(requested::contains)
            .toList();
        if (ordered.isEmpty()) {
            throw new BusinessRuleException("NO_PAGES_ENABLED", "At least one page must remain enabled for a company.");
        }

        List<String> prev = List.copyOf(c.getEnabledPages());
        c.setEnabledPages(ordered);
        c = companyRepository.save(c);
        auditService.record(
            c.getId(),
            "COMPANY_PAGE_ACCESS_UPDATED",
            "COMPANY",
            c.getId(),
            Map.of("enabledPages", prev),
            Map.of("enabledPages", ordered),
            "Super Admin updated enabled tenant pages"
        );
        return toDto(c);
    }

    private void seedDefaultLeaveTypes(UUID companyId) {
        record SeedLT(String name, String code, boolean paid, int days, boolean doc) {}
        List<SeedLT> defaults = List.of(
            new SeedLT("Casual Leave", "CL", true, 12, false),
            new SeedLT("Sick Leave", "SL", true, 10, true),
            new SeedLT("Earned Leave", "EL", true, 15, false),
            new SeedLT("Unpaid Leave", "UL", false, 30, false)
        );
        for (SeedLT s : defaults) {
            LeaveTypeEntity lt = new LeaveTypeEntity();
            lt.setCompanyId(companyId);
            lt.setName(s.name());
            lt.setCode(s.code());
            lt.setPaid(s.paid());
            lt.setAnnualAllowanceDays(s.days());
            lt.setRequiresDocument(s.doc());
            leaveTypeRepository.save(lt);
        }
    }

    public CompanyDto toDto(CompanyEntity c) {
        long activeCount = employeeRepository.countByCompanyIdAndStatusAndDeletedAtIsNull(c.getId(), "ACTIVE");
        UserEntity primaryAdmin = userRepository.findCompanyAdminsByCompanyId(c.getId()).stream().findFirst().orElse(null);
        SubscriptionPlanEntity plan = subscriptionRepository.findTopByCompanyIdOrderByCreatedAtDesc(c.getId())
            .flatMap(sub -> planRepository.findById(sub.getPlanId()))
            .orElse(null);
        Integer planLimit = plan != null ? plan.getMaxEmployees() : null;
        Integer effectiveLimit = c.getMaxEmployeesOverride() != null ? c.getMaxEmployeesOverride() : planLimit;
        return new CompanyDto(
            c.getId(), c.getName(), c.getSlug(), c.getLegalName(), c.getIndustry(),
            c.getEmail(), c.getPhone(), c.getWebsite(), c.getAddress(), c.getTimezone(),
            c.getCurrency(), c.getStatus(), c.isGeofenceEnabled(), c.isAllowGeofenceException(),
            c.isRequireFaceLiveness(), c.getFaceMatchThreshold(), c.getFaceDetectionThreshold(),
            c.getBiometricRetentionDays(),
            List.copyOf(c.getEnabledPages()),
            c.isPfEnabled(),
            c.isEsiEnabled(),
            c.getPfEmployeeRate(),
            c.getPfEmployerRate(),
            c.getEsiEmployeeRate(),
            c.getEsiEmployerRate(),
            c.getBasicSalaryPct(),
            primaryAdmin != null ? primaryAdmin.getEmail() : null,
            primaryAdmin != null ? primaryAdmin.getFullName() : null,
            effectiveLimit,
            c.getMaxEmployeesOverride(),
            plan != null ? plan.getName() : null,
            activeCount, c.getCreatedAt()
        );
    }
}
