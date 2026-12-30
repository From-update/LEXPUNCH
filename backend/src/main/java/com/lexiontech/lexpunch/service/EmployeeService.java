package com.lexiontech.lexpunch.service;

import com.lexiontech.lexpunch.common.BusinessRuleException;
import com.lexiontech.lexpunch.common.PageResponse;
import com.lexiontech.lexpunch.common.ResourceNotFoundException;
import com.lexiontech.lexpunch.domain.*;
import com.lexiontech.lexpunch.dto.OrganizationDtos.*;
import com.lexiontech.lexpunch.repository.*;
import com.lexiontech.lexpunch.security.TenantGuard;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.criteria.Predicate;
import java.time.Instant;
import java.util.*;

@Service
public class EmployeeService {

    private static final Set<String> ASSIGNABLE_COMPANY_ROLES = Set.of(
        "EMPLOYEE", "DEPARTMENT_MANAGER", "HR_MANAGER", "COMPANY_ADMIN"
    );

    private final EmployeeRepository employeeRepository;
    private final CompanyRepository companyRepository;
    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final UserRoleRepository userRoleRepository;
    private final BranchRepository branchRepository;
    private final DepartmentRepository departmentRepository;
    private final SubscriptionRepository subscriptionRepository;
    private final SubscriptionPlanRepository planRepository;
    private final FaceTemplateRepository faceTemplateRepository;
    private final FaceBiometricService faceBiometricService;
    private final MediaArchiveService mediaArchiveService;
    private final PasswordEncoder passwordEncoder;
    private final TenantGuard tenantGuard;
    private final AuditService auditService;

    public EmployeeService(
        EmployeeRepository employeeRepository,
        CompanyRepository companyRepository,
        UserRepository userRepository,
        RoleRepository roleRepository,
        UserRoleRepository userRoleRepository,
        BranchRepository branchRepository,
        DepartmentRepository departmentRepository,
        SubscriptionRepository subscriptionRepository,
        SubscriptionPlanRepository planRepository,
        FaceTemplateRepository faceTemplateRepository,
        FaceBiometricService faceBiometricService,
        MediaArchiveService mediaArchiveService,
        PasswordEncoder passwordEncoder,
        TenantGuard tenantGuard,
        AuditService auditService
    ) {
        this.employeeRepository = employeeRepository;
        this.companyRepository = companyRepository;
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.userRoleRepository = userRoleRepository;
        this.branchRepository = branchRepository;
        this.departmentRepository = departmentRepository;
        this.subscriptionRepository = subscriptionRepository;
        this.planRepository = planRepository;
        this.faceTemplateRepository = faceTemplateRepository;
        this.faceBiometricService = faceBiometricService;
        this.mediaArchiveService = mediaArchiveService;
        this.passwordEncoder = passwordEncoder;
        this.tenantGuard = tenantGuard;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public PageResponse<EmployeeDto> listEmployees(
        UUID branchId, UUID departmentId, String status, String search, Pageable pageable
    ) {
        UUID companyId = tenantGuard.requireCompanyId();
        Specification<EmployeeEntity> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("companyId"), companyId));
            predicates.add(cb.isNull(root.get("deletedAt")));
            if (branchId != null) {
                predicates.add(cb.equal(root.get("branchId"), branchId));
            }
            if (departmentId != null) {
                predicates.add(cb.equal(root.get("departmentId"), departmentId));
            }
            if (status != null && !status.isBlank()) {
                predicates.add(cb.equal(root.get("status"), status.trim().toUpperCase()));
            }
            if (search != null && !search.isBlank()) {
                String pattern = "%" + search.trim().toLowerCase() + "%";
                predicates.add(cb.or(
                    cb.like(cb.lower(root.get("firstName")), pattern),
                    cb.like(cb.lower(root.get("lastName")), pattern),
                    cb.like(cb.lower(root.get("employeeCode")), pattern),
                    cb.like(cb.lower(root.get("workEmail")), pattern)
                ));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
        return PageResponse.from(employeeRepository.findAll(spec, pageable).map(this::toDto));
    }

    @Transactional(readOnly = true)
    public EmployeeDto getEmployee(UUID id) {
        UUID companyId = tenantGuard.requireCompanyId();
        EmployeeEntity emp = employeeRepository.findByIdAndCompanyIdAndDeletedAtIsNull(id, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Employee not found."));
        return toDto(emp);
    }

    @Transactional
    public EmployeeDto createEmployee(CreateEmployeeRequest req) {
        return createEmployee(req, null);
    }

    @Transactional
    public EmployeeDto createEmployee(CreateEmployeeRequest req, String ipAddress) {
        UUID companyId = tenantGuard.requireCompanyId();
        enforceSubscriptionEmployeeLimit(companyId);

        String code = req.employeeCode().trim().toUpperCase();
        String email = req.workEmail().trim().toLowerCase();

        if (employeeRepository.existsByCompanyIdAndEmployeeCodeAndDeletedAtIsNull(companyId, code)) {
            throw new BusinessRuleException("EMPLOYEE_CODE_EXISTS", "Employee code already exists in this company.");
        }
        if (employeeRepository.existsByCompanyIdAndWorkEmailIgnoreCaseAndDeletedAtIsNull(companyId, email)
            || userRepository.existsByEmailIgnoreCase(email)) {
            throw new BusinessRuleException("EMAIL_EXISTS", "Email is already registered.");
        }

        validateOrgReferences(companyId, req.branchId(), req.departmentId(), req.reportingManagerId());

        String roleName = (req.roleName() != null && !req.roleName().isBlank())
            ? req.roleName().trim().toUpperCase()
            : "EMPLOYEE";
        if (!ASSIGNABLE_COMPANY_ROLES.contains(roleName)) {
            throw new BusinessRuleException("INVALID_ROLE", "Role cannot be assigned: " + roleName);
        }

        UserEntity user = new UserEntity();
        user.setCompanyId(companyId);
        user.setEmail(email);
        user.setPasswordHash(passwordEncoder.encode(req.initialPassword()));
        user.setFullName((req.firstName().trim() + " " + req.lastName().trim()).trim());
        user.setPhone(req.phone());
        user.setStatus("ACTIVE");
        user = userRepository.save(user);

        RoleEntity role = roleRepository.findByName(roleName)
            .orElseThrow(() -> new BusinessRuleException("ROLE_NOT_FOUND", "Role not found: " + roleName));
        UserRoleEntity ur = new UserRoleEntity();
        ur.setUserId(user.getId());
        ur.setRoleId(role.getId());
        ur.setCompanyId(companyId);
        userRoleRepository.save(ur);

        EmployeeEntity emp = new EmployeeEntity();
        emp.setCompanyId(companyId);
        emp.setUserId(user.getId());
        emp.setBranchId(req.branchId());
        emp.setDepartmentId(req.departmentId());
        emp.setEmployeeCode(code);
        emp.setFirstName(req.firstName().trim());
        emp.setLastName(req.lastName().trim());
        emp.setWorkEmail(email);
        emp.setPhone(req.phone());
        emp.setDesignation(req.designation());
        emp.setEmploymentType(req.employmentType() != null && !req.employmentType().isBlank() ? req.employmentType() : "FULL_TIME");
        emp.setJoiningDate(req.joiningDate());
        emp.setReportingManagerId(req.reportingManagerId());
        emp.setManualAttendanceAllowed(req.manualAttendanceAllowed() == null || req.manualAttendanceAllowed());
        emp.setAnnualCtcInr(req.annualCtcInr() != null ? req.annualCtcInr() : java.math.BigDecimal.ZERO);
        emp.setPfApplicable(req.pfApplicable() == null || req.pfApplicable());
        emp.setEsiApplicable(req.esiApplicable() == null || req.esiApplicable());
        emp.setStatus("ACTIVE");
        emp.setFaceEnrollmentStatus("NOT_ENROLLED");
        emp = employeeRepository.save(emp);

        List<String> biometricFrames = resolveIncomingBiometricFrames(req.faceFramesB64(), req.facePhotoB64());
        if (!biometricFrames.isEmpty()) {
            faceBiometricService.enrollEmployeeFramesByAdmin(
                companyId, emp.getId(), biometricFrames, req.biometricConsentConfirmed(), ipAddress
            );
            emp = employeeRepository.findByIdAndCompanyIdAndDeletedAtIsNull(emp.getId(), companyId).orElse(emp);
        }

        syncSubscriptionActiveCount(companyId);
        auditService.record(companyId, "EMPLOYEE_CREATED", "EMPLOYEE", emp.getId(), null,
            Map.of("employeeCode", code, "email", email, "role", roleName), "Employee created");
        return toDto(emp);
    }

    @Transactional
    public EmployeeDto updateEmployee(UUID id, UpdateEmployeeRequest req) {
        return updateEmployee(id, req, null);
    }

    @Transactional
    public EmployeeDto updateEmployee(UUID id, UpdateEmployeeRequest req, String ipAddress) {
        UUID companyId = tenantGuard.requireCompanyId();
        EmployeeEntity emp = employeeRepository.findByIdAndCompanyIdAndDeletedAtIsNull(id, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Employee not found."));

        validateOrgReferences(companyId, req.branchId(), req.departmentId(), req.reportingManagerId());

        emp.setFirstName(req.firstName().trim());
        emp.setLastName(req.lastName().trim());
        emp.setPhone(req.phone());
        emp.setDesignation(req.designation());
        if (req.employmentType() != null && !req.employmentType().isBlank()) emp.setEmploymentType(req.employmentType());
        emp.setBranchId(req.branchId());
        emp.setDepartmentId(req.departmentId());
        emp.setReportingManagerId(req.reportingManagerId());
        if (req.manualAttendanceAllowed() != null) emp.setManualAttendanceAllowed(req.manualAttendanceAllowed());
        if (req.annualCtcInr() != null) emp.setAnnualCtcInr(req.annualCtcInr());
        if (req.pfApplicable() != null) emp.setPfApplicable(req.pfApplicable());
        if (req.esiApplicable() != null) emp.setEsiApplicable(req.esiApplicable());

        if (req.status() != null && !req.status().isBlank()) {
            String nextStatus = req.status().trim().toUpperCase();
            if ("ACTIVE".equals(nextStatus) && !"ACTIVE".equals(emp.getStatus())) {
                enforceSubscriptionEmployeeLimit(companyId);
            }
            emp.setStatus(nextStatus);
            final String updatedFullName = emp.getFullName();
            final String updatedPhone = emp.getPhone();
            userRepository.findByIdAndCompanyIdAndDeletedAtIsNull(emp.getUserId(), companyId).ifPresent(u -> {
                u.setStatus("ACTIVE".equals(nextStatus) ? "ACTIVE" : "SUSPENDED");
                u.setFullName(updatedFullName);
                u.setPhone(updatedPhone);
                userRepository.save(u);
            });
        }

        if (req.newPassword() != null && !req.newPassword().isBlank()) {
            final String encodedPassword = passwordEncoder.encode(req.newPassword().trim());
            userRepository.findByIdAndCompanyIdAndDeletedAtIsNull(emp.getUserId(), companyId).ifPresent(u -> {
                u.setPasswordHash(encodedPassword);
                u.setFailedLoginAttempts(0);
                u.setLockedUntil(null);
                u.setPasswordChangedAt(Instant.now());
                if ("LOCKED".equals(u.getStatus())) {
                    u.setStatus("ACTIVE");
                }
                userRepository.save(u);
            });
            auditService.record(companyId, "EMPLOYEE_PASSWORD_RESET", "EMPLOYEE", emp.getId(), null, Map.of("email", emp.getWorkEmail()), "Admin reset employee login password");
        }

        if (req.roleName() != null && !req.roleName().isBlank()) {
            String roleName = req.roleName().trim().toUpperCase();
            if (!ASSIGNABLE_COMPANY_ROLES.contains(roleName)) {
                throw new BusinessRuleException("INVALID_ROLE", "Role cannot be assigned: " + roleName);
            }
            RoleEntity role = roleRepository.findByName(roleName)
                .orElseThrow(() -> new BusinessRuleException("ROLE_NOT_FOUND", "Role not found."));
            List<UserRoleEntity> existingRoles = userRoleRepository.findByUserId(emp.getUserId());
            boolean alreadyExactRole = existingRoles.size() == 1
                && existingRoles.get(0).getRoleId().equals(role.getId());
            if (!alreadyExactRole) {
                if (!existingRoles.isEmpty()) {
                    userRoleRepository.deleteByUserId(emp.getUserId());
                    // Flush removals before inserting so Hibernate does not execute INSERT before DELETE
                    // and violate uq_user_roles_user_role.
                    userRoleRepository.flush();
                }
                UserRoleEntity ur = new UserRoleEntity();
                ur.setUserId(emp.getUserId());
                ur.setRoleId(role.getId());
                ur.setCompanyId(companyId);
                userRoleRepository.save(ur);
            }
        }

        emp = employeeRepository.save(emp);

        List<String> biometricFrames = resolveIncomingBiometricFrames(req.faceFramesB64(), req.facePhotoB64());
        if (!biometricFrames.isEmpty()) {
            faceBiometricService.enrollEmployeeFramesByAdmin(
                companyId, emp.getId(), biometricFrames, req.biometricConsentConfirmed(), ipAddress
            );
            emp = employeeRepository.findByIdAndCompanyIdAndDeletedAtIsNull(emp.getId(), companyId).orElse(emp);
        }

        syncSubscriptionActiveCount(companyId);
        auditService.record(companyId, "EMPLOYEE_UPDATED", "EMPLOYEE", emp.getId(), null, Map.of("status", emp.getStatus()), "Employee updated");
        return toDto(emp);
    }

    @Transactional
    public EmployeeDto updateOwnProfile(UpdateOwnProfileRequest req) {
        UUID companyId = tenantGuard.requireCompanyId();
        UUID empId = tenantGuard.requireEmployeeId();
        EmployeeEntity emp = employeeRepository.findByIdAndCompanyIdAndDeletedAtIsNull(empId, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Employee profile not found."));
        emp.setPhone(req.phone());
        emp = employeeRepository.save(emp);
        userRepository.findByIdAndCompanyIdAndDeletedAtIsNull(emp.getUserId(), companyId).ifPresent(u -> {
            u.setPhone(req.phone());
            userRepository.save(u);
        });
        return toDto(emp);
    }

    @Transactional
    public void deleteEmployee(UUID id) {
        UUID companyId = tenantGuard.requireCompanyId();
        EmployeeEntity emp = employeeRepository.findByIdAndCompanyIdAndDeletedAtIsNull(id, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Employee not found."));

        // Revoke active biometric templates on deletion
        for (FaceTemplateEntity ft : faceTemplateRepository.findByCompanyIdAndEmployeeIdAndStatus(companyId, id, "ACTIVE")) {
            ft.setStatus("DELETED");
            ft.setRevokedAt(Instant.now());
            ft.setRevocationReason("Employee account deactivated/deleted");
            faceTemplateRepository.save(ft);
        }

        emp.setStatus("TERMINATED");
        emp.setFaceEnrollmentStatus("REVOKED");
        emp.setPhotoMediaPath(null);
        emp.setDeletedAt(Instant.now());
        employeeRepository.save(emp);
        mediaArchiveService.purgeEmployeeMedia(companyId, emp);

        userRepository.findByIdAndCompanyIdAndDeletedAtIsNull(emp.getUserId(), companyId).ifPresent(u -> {
            u.setStatus("SUSPENDED");
            u.setDeletedAt(Instant.now());
            userRepository.save(u);
        });

        syncSubscriptionActiveCount(companyId);
        auditService.record(companyId, "EMPLOYEE_DELETED", "EMPLOYEE", emp.getId(), null, null, "Employee deactivated and biometric templates deleted");
    }

    private void enforceSubscriptionEmployeeLimit(UUID companyId) {
        CompanyEntity company = companyRepository.findByIdAndDeletedAtIsNull(companyId).orElse(null);
        Optional<SubscriptionEntity> subOpt = subscriptionRepository.findTopByCompanyIdOrderByCreatedAtDesc(companyId);
        SubscriptionEntity sub = subOpt.orElse(null);
        if (sub != null && ("EXPIRED".equals(sub.getStatus()) || "CANCELLED".equals(sub.getStatus()))) {
            throw new BusinessRuleException("SUBSCRIPTION_INACTIVE", "Company subscription is expired or cancelled. Please renew before adding employees.");
        }
        SubscriptionPlanEntity plan = sub != null ? planRepository.findById(sub.getPlanId()).orElse(null) : null;
        Integer effectiveLimit = (company != null && company.getMaxEmployeesOverride() != null)
            ? company.getMaxEmployeesOverride()
            : (plan != null ? plan.getMaxEmployees() : null);

        if (effectiveLimit != null) {
            long currentActive = employeeRepository.countByCompanyIdAndStatusAndDeletedAtIsNull(companyId, "ACTIVE");
            if (currentActive >= effectiveLimit) {
                String planLabel = plan != null ? plan.getName() : "configured";
                throw new BusinessRuleException(
                    "SUBSCRIPTION_LIMIT_REACHED",
                    "Active employee limit (" + effectiveLimit + ") reached for plan " + planLabel + ". Upgrade your subscription or adjust the company employee limit."
                );
            }
        }
    }

    private void syncSubscriptionActiveCount(UUID companyId) {
        subscriptionRepository.findTopByCompanyIdOrderByCreatedAtDesc(companyId).ifPresent(sub -> {
            int count = (int) employeeRepository.countByCompanyIdAndStatusAndDeletedAtIsNull(companyId, "ACTIVE");
            sub.setActiveEmployeeCount(count);
            subscriptionRepository.save(sub);
        });
    }

    private List<String> resolveIncomingBiometricFrames(List<String> framesB64, String photoB64) {
        if (framesB64 != null && !framesB64.isEmpty()) {
            List<String> clean = framesB64.stream()
                .filter(Objects::nonNull)
                .map(String::trim)
                .filter(s -> !s.isBlank())
                .toList();
            if (!clean.isEmpty()) {
                return clean;
            }
        }
        if (photoB64 != null && !photoB64.isBlank()) {
            return List.of(photoB64.trim());
        }
        return List.of();
    }

    private void validateOrgReferences(UUID companyId, UUID branchId, UUID departmentId, UUID managerId) {
        if (branchId != null) {
            branchRepository.findByIdAndCompanyIdAndDeletedAtIsNull(branchId, companyId)
                .orElseThrow(() -> new ResourceNotFoundException("Branch not found in company."));
        }
        if (departmentId != null) {
            departmentRepository.findByIdAndCompanyIdAndDeletedAtIsNull(departmentId, companyId)
                .orElseThrow(() -> new ResourceNotFoundException("Department not found in company."));
        }
        if (managerId != null) {
            employeeRepository.findByIdAndCompanyIdAndDeletedAtIsNull(managerId, companyId)
                .orElseThrow(() -> new ResourceNotFoundException("Reporting manager not found in company."));
        }
    }

    public EmployeeDto toDto(EmployeeEntity emp) {
        String branchName = emp.getBranchId() != null
            ? branchRepository.findByIdAndCompanyIdAndDeletedAtIsNull(emp.getBranchId(), emp.getCompanyId())
                .map(BranchEntity::getName).orElse(null)
            : null;
        String deptName = emp.getDepartmentId() != null
            ? departmentRepository.findByIdAndCompanyIdAndDeletedAtIsNull(emp.getDepartmentId(), emp.getCompanyId())
                .map(DepartmentEntity::getName).orElse(null)
            : null;
        String roleName = userRepository.findRoleNamesByUserId(emp.getUserId()).stream().findFirst().orElse("EMPLOYEE");

        return new EmployeeDto(
            emp.getId(), emp.getCompanyId(), emp.getUserId(), emp.getBranchId(), branchName,
            emp.getDepartmentId(), deptName, emp.getEmployeeCode(), emp.getFirstName(), emp.getLastName(),
            emp.getFullName(), emp.getWorkEmail(), emp.getPhone(), emp.getDesignation(),
            emp.getEmploymentType(), emp.getJoiningDate(), emp.getReportingManagerId(),
            emp.getStatus(), emp.getFaceEnrollmentStatus(), emp.getFaceEnrolledAt(),
            emp.isManualAttendanceAllowed(),
            emp.getAnnualCtcInr(), emp.isPfApplicable(), emp.isEsiApplicable(),
            roleName,
            emp.getPhotoMediaPath() != null && !emp.getPhotoMediaPath().isBlank(),
            emp.getCreatedAt()
        );
    }
}
