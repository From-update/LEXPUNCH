package com.lexiontech.lexpunch.service;

import com.lexiontech.lexpunch.common.BusinessRuleException;
import com.lexiontech.lexpunch.common.PageResponse;
import com.lexiontech.lexpunch.common.ResourceNotFoundException;
import com.lexiontech.lexpunch.domain.BranchEntity;
import com.lexiontech.lexpunch.domain.DepartmentEntity;
import com.lexiontech.lexpunch.dto.OrganizationDtos.*;
import com.lexiontech.lexpunch.repository.BranchRepository;
import com.lexiontech.lexpunch.repository.DepartmentRepository;
import com.lexiontech.lexpunch.security.TenantGuard;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

@Service
public class BranchDepartmentService {

    private final BranchRepository branchRepository;
    private final DepartmentRepository departmentRepository;
    private final TenantGuard tenantGuard;
    private final AuditService auditService;

    public BranchDepartmentService(
        BranchRepository branchRepository,
        DepartmentRepository departmentRepository,
        TenantGuard tenantGuard,
        AuditService auditService
    ) {
        this.branchRepository = branchRepository;
        this.departmentRepository = departmentRepository;
        this.tenantGuard = tenantGuard;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public PageResponse<BranchDto> listBranches(Pageable pageable) {
        UUID companyId = tenantGuard.requireCompanyId();
        return PageResponse.from(branchRepository.findByCompanyIdAndDeletedAtIsNull(companyId, pageable).map(this::toBranchDto));
    }

    @Transactional
    public BranchDto createBranch(BranchRequest req) {
        UUID companyId = tenantGuard.requireCompanyId();
        if (branchRepository.existsByCompanyIdAndCodeAndDeletedAtIsNull(companyId, req.code().trim().toUpperCase())) {
            throw new BusinessRuleException("BRANCH_CODE_EXISTS", "Branch code already exists in your company.");
        }
        BranchEntity b = new BranchEntity();
        b.setCompanyId(companyId);
        applyBranch(b, req);
        b = branchRepository.save(b);
        auditService.record(companyId, "BRANCH_CREATED", "BRANCH", b.getId(), null, Map.of("name", b.getName(), "code", b.getCode()), null);
        return toBranchDto(b);
    }

    @Transactional
    public BranchDto updateBranch(UUID id, BranchRequest req) {
        UUID companyId = tenantGuard.requireCompanyId();
        BranchEntity b = branchRepository.findByIdAndCompanyIdAndDeletedAtIsNull(id, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Branch not found."));
        applyBranch(b, req);
        b = branchRepository.save(b);
        auditService.record(companyId, "BRANCH_UPDATED", "BRANCH", b.getId(), null, Map.of("name", b.getName()), null);
        return toBranchDto(b);
    }

    @Transactional
    public void deleteBranch(UUID id) {
        UUID companyId = tenantGuard.requireCompanyId();
        BranchEntity b = branchRepository.findByIdAndCompanyIdAndDeletedAtIsNull(id, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Branch not found."));
        b.setActive(false);
        b.setDeletedAt(Instant.now());
        branchRepository.save(b);
        auditService.record(companyId, "BRANCH_DELETED", "BRANCH", b.getId(), null, null, "Soft deleted branch");
    }

    @Transactional(readOnly = true)
    public PageResponse<DepartmentDto> listDepartments(Pageable pageable) {
        UUID companyId = tenantGuard.requireCompanyId();
        return PageResponse.from(departmentRepository.findByCompanyIdAndDeletedAtIsNull(companyId, pageable).map(this::toDepartmentDto));
    }

    @Transactional
    public DepartmentDto createDepartment(DepartmentRequest req) {
        UUID companyId = tenantGuard.requireCompanyId();
        if (departmentRepository.existsByCompanyIdAndCodeAndDeletedAtIsNull(companyId, req.code().trim().toUpperCase())) {
            throw new BusinessRuleException("DEPARTMENT_CODE_EXISTS", "Department code already exists in your company.");
        }
        if (req.branchId() != null) {
            branchRepository.findByIdAndCompanyIdAndDeletedAtIsNull(req.branchId(), companyId)
                .orElseThrow(() -> new ResourceNotFoundException("Branch not found in your company."));
        }
        DepartmentEntity d = new DepartmentEntity();
        d.setCompanyId(companyId);
        applyDepartment(d, req);
        d = departmentRepository.save(d);
        auditService.record(companyId, "DEPARTMENT_CREATED", "DEPARTMENT", d.getId(), null, Map.of("name", d.getName(), "code", d.getCode()), null);
        return toDepartmentDto(d);
    }

    @Transactional
    public DepartmentDto updateDepartment(UUID id, DepartmentRequest req) {
        UUID companyId = tenantGuard.requireCompanyId();
        DepartmentEntity d = departmentRepository.findByIdAndCompanyIdAndDeletedAtIsNull(id, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Department not found."));
        if (req.branchId() != null) {
            branchRepository.findByIdAndCompanyIdAndDeletedAtIsNull(req.branchId(), companyId)
                .orElseThrow(() -> new ResourceNotFoundException("Branch not found in your company."));
        }
        applyDepartment(d, req);
        d = departmentRepository.save(d);
        auditService.record(companyId, "DEPARTMENT_UPDATED", "DEPARTMENT", d.getId(), null, Map.of("name", d.getName()), null);
        return toDepartmentDto(d);
    }

    @Transactional
    public void deleteDepartment(UUID id) {
        UUID companyId = tenantGuard.requireCompanyId();
        DepartmentEntity d = departmentRepository.findByIdAndCompanyIdAndDeletedAtIsNull(id, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Department not found."));
        d.setActive(false);
        d.setDeletedAt(Instant.now());
        departmentRepository.save(d);
        auditService.record(companyId, "DEPARTMENT_DELETED", "DEPARTMENT", d.getId(), null, null, "Soft deleted department");
    }

    private void applyBranch(BranchEntity b, BranchRequest req) {
        b.setName(req.name().trim());
        b.setCode(req.code().trim().toUpperCase());
        b.setAddress(req.address());
        b.setCity(req.city());
        b.setState(req.state());
        b.setCountry(req.country() != null && !req.country().isBlank() ? req.country() : "India");
        b.setPostalCode(req.postalCode());
        b.setTimezone(req.timezone());
        b.setLatitude(req.latitude());
        b.setLongitude(req.longitude());
        b.setHeadquarters(req.headquarters());
        b.setActive(req.active());
    }

    private void applyDepartment(DepartmentEntity d, DepartmentRequest req) {
        d.setBranchId(req.branchId());
        d.setName(req.name().trim());
        d.setCode(req.code().trim().toUpperCase());
        d.setDescription(req.description());
        d.setManagerEmployeeId(req.managerEmployeeId());
        d.setActive(req.active());
    }

    private BranchDto toBranchDto(BranchEntity b) {
        return new BranchDto(
            b.getId(), b.getCompanyId(), b.getName(), b.getCode(), b.getAddress(),
            b.getCity(), b.getState(), b.getCountry(), b.getPostalCode(), b.getTimezone(),
            b.getLatitude(), b.getLongitude(), b.isHeadquarters(), b.isActive()
        );
    }

    private DepartmentDto toDepartmentDto(DepartmentEntity d) {
        return new DepartmentDto(
            d.getId(), d.getCompanyId(), d.getBranchId(), d.getName(), d.getCode(),
            d.getDescription(), d.getManagerEmployeeId(), d.isActive()
        );
    }
}
