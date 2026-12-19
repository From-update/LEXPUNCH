package com.lexiontech.lexpunch.controller;

import com.lexiontech.lexpunch.common.ApiResponse;
import com.lexiontech.lexpunch.common.PageResponse;
import com.lexiontech.lexpunch.domain.AuditLogEntity;
import com.lexiontech.lexpunch.dto.OrganizationDtos.*;
import com.lexiontech.lexpunch.security.TenantContext;
import com.lexiontech.lexpunch.security.TenantGuard;
import com.lexiontech.lexpunch.service.AuditService;
import com.lexiontech.lexpunch.service.BranchDepartmentService;
import com.lexiontech.lexpunch.service.CompanyService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "Organization & Governance", description = "Branches, departments, company settings, and audit logs")
public class OrganizationController {

    private final BranchDepartmentService branchDepartmentService;
    private final CompanyService companyService;
    private final AuditService auditService;
    private final TenantGuard tenantGuard;

    public OrganizationController(
        BranchDepartmentService branchDepartmentService,
        CompanyService companyService,
        AuditService auditService,
        TenantGuard tenantGuard
    ) {
        this.branchDepartmentService = branchDepartmentService;
        this.companyService = companyService;
        this.auditService = auditService;
        this.tenantGuard = tenantGuard;
    }

    @GetMapping("/branches")
    @PreAuthorize("hasAuthority('PERM_BRANCH_READ')")
    public ApiResponse<PageResponse<BranchDto>> listBranches(
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "50") int size
    ) {
        return ApiResponse.ok(branchDepartmentService.listBranches(PageRequest.of(page, size)));
    }

    @PostMapping("/branches")
    @PreAuthorize("hasAuthority('PERM_BRANCH_WRITE')")
    public ApiResponse<BranchDto> createBranch(@Valid @RequestBody BranchRequest req) {
        return ApiResponse.ok("Branch created", branchDepartmentService.createBranch(req));
    }

    @PutMapping("/branches/{id}")
    @PreAuthorize("hasAuthority('PERM_BRANCH_WRITE')")
    public ApiResponse<BranchDto> updateBranch(@PathVariable UUID id, @Valid @RequestBody BranchRequest req) {
        return ApiResponse.ok("Branch updated", branchDepartmentService.updateBranch(id, req));
    }

    @DeleteMapping("/branches/{id}")
    @PreAuthorize("hasAuthority('PERM_BRANCH_WRITE')")
    public ApiResponse<Void> deleteBranch(@PathVariable UUID id) {
        branchDepartmentService.deleteBranch(id);
        return ApiResponse.ok("Branch deleted", null);
    }

    @GetMapping("/departments")
    @PreAuthorize("hasAuthority('PERM_DEPARTMENT_READ')")
    public ApiResponse<PageResponse<DepartmentDto>> listDepartments(
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "50") int size
    ) {
        return ApiResponse.ok(branchDepartmentService.listDepartments(PageRequest.of(page, size)));
    }

    @PostMapping("/departments")
    @PreAuthorize("hasAuthority('PERM_DEPARTMENT_WRITE')")
    public ApiResponse<DepartmentDto> createDepartment(@Valid @RequestBody DepartmentRequest req) {
        return ApiResponse.ok("Department created", branchDepartmentService.createDepartment(req));
    }

    @PutMapping("/departments/{id}")
    @PreAuthorize("hasAuthority('PERM_DEPARTMENT_WRITE')")
    public ApiResponse<DepartmentDto> updateDepartment(@PathVariable UUID id, @Valid @RequestBody DepartmentRequest req) {
        return ApiResponse.ok("Department updated", branchDepartmentService.updateDepartment(id, req));
    }

    @DeleteMapping("/departments/{id}")
    @PreAuthorize("hasAuthority('PERM_DEPARTMENT_WRITE')")
    public ApiResponse<Void> deleteDepartment(@PathVariable UUID id) {
        branchDepartmentService.deleteDepartment(id);
        return ApiResponse.ok("Department deleted", null);
    }

    @GetMapping("/settings")
    @PreAuthorize("hasAnyRole('COMPANY_ADMIN','HR_MANAGER','SUPER_ADMIN')")
    public ApiResponse<CompanyDto> getSettings() {
        UUID companyId = tenantGuard.requireCompanyId();
        return ApiResponse.ok(companyService.getCompany(companyId));
    }

    @PutMapping("/settings")
    @PreAuthorize("hasAuthority('PERM_COMPANY_SETTINGS_MANAGE')")
    public ApiResponse<CompanyDto> updateSettings(@Valid @RequestBody UpdateCompanyRequest req) {
        UUID companyId = tenantGuard.requireCompanyId();
        return ApiResponse.ok("Settings updated", companyService.updateCompany(companyId, req));
    }

    @PatchMapping("/settings/face-accuracy")
    @PreAuthorize("hasAuthority('PERM_COMPANY_SETTINGS_MANAGE')")
    public ApiResponse<CompanyDto> updateFaceAccuracy(@Valid @RequestBody FaceAccuracyRequest req) {
        UUID companyId = tenantGuard.requireCompanyId();
        return ApiResponse.ok("Face accuracy settings updated", companyService.updateFaceAccuracy(companyId, req));
    }

    @GetMapping("/audit-logs")
    @PreAuthorize("hasAuthority('PERM_AUDIT_LOG_READ')")
    public ApiResponse<PageResponse<AuditLogEntity>> listAuditLogs(
        @RequestParam(required = false) UUID companyId,
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "50") int size
    ) {
        boolean isSuper = TenantContext.isPlatformAdmin();
        UUID effectiveCompanyId = isSuper ? companyId : tenantGuard.requireCompanyId();
        return ApiResponse.ok(PageResponse.from(auditService.listLogs(effectiveCompanyId, isSuper, PageRequest.of(page, size))));
    }
}
