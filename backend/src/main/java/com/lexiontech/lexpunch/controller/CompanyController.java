package com.lexiontech.lexpunch.controller;

import com.lexiontech.lexpunch.common.ApiResponse;
import com.lexiontech.lexpunch.common.PageResponse;
import com.lexiontech.lexpunch.dto.OrganizationDtos.*;
import com.lexiontech.lexpunch.service.CompanyService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/companies")
@Tag(name = "Companies", description = "Multi-tenant company onboarding and management")
public class CompanyController {

    private final CompanyService companyService;

    public CompanyController(CompanyService companyService) {
        this.companyService = companyService;
    }

    @GetMapping
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    public ApiResponse<PageResponse<CompanyDto>> listCompanies(
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "20") int size
    ) {
        return ApiResponse.ok(companyService.listCompanies(PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"))));
    }

    @PostMapping
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    public ApiResponse<CompanyDto> createCompany(@Valid @RequestBody CreateCompanyRequest request) {
        return ApiResponse.ok("Company created", companyService.createCompany(request));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','COMPANY_ADMIN','HR_MANAGER')")
    public ApiResponse<CompanyDto> getCompany(@PathVariable UUID id) {
        return ApiResponse.ok(companyService.getCompany(id));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('SUPER_ADMIN') or hasAuthority('PERM_COMPANY_SETTINGS_MANAGE')")
    public ApiResponse<CompanyDto> updateCompany(@PathVariable UUID id, @Valid @RequestBody UpdateCompanyRequest request) {
        return ApiResponse.ok("Company updated", companyService.updateCompany(id, request));
    }

    @GetMapping("/pages-catalog")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    public ApiResponse<List<PageCatalogItem>> getPagesCatalog() {
        return ApiResponse.ok(companyService.getPagesCatalog());
    }

    @PatchMapping("/{id}/status")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    public ApiResponse<CompanyDto> updateCompanyStatus(@PathVariable UUID id, @Valid @RequestBody CompanyStatusRequest request) {
        return ApiResponse.ok("Company status updated", companyService.updateStatus(id, request.status()));
    }

    @PutMapping("/{id}/page-access")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    public ApiResponse<CompanyDto> updateCompanyPageAccess(@PathVariable UUID id, @Valid @RequestBody PageAccessUpdateRequest request) {
        return ApiResponse.ok("Company page access updated", companyService.updatePageAccess(id, request));
    }

    @PatchMapping("/{id}/admin-password")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    public ApiResponse<CompanyDto> updateCompanyAdminPassword(
        @PathVariable UUID id,
        @Valid @RequestBody CompanyAdminPasswordRequest request
    ) {
        return ApiResponse.ok("Company admin password updated", companyService.updateCompanyAdminPassword(id, request));
    }

    @PatchMapping("/{id}/employee-limit")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    public ApiResponse<CompanyDto> updateCompanyEmployeeLimit(
        @PathVariable UUID id,
        @Valid @RequestBody CompanyEmployeeLimitRequest request
    ) {
        return ApiResponse.ok("Company employee limit updated", companyService.updateCompanyEmployeeLimit(id, request));
    }
}
