package com.lexiontech.lexpunch.service;

import com.lexiontech.lexpunch.common.BusinessRuleException;
import com.lexiontech.lexpunch.common.PageResponse;
import com.lexiontech.lexpunch.common.ResourceNotFoundException;
import com.lexiontech.lexpunch.common.StorageService;
import com.lexiontech.lexpunch.domain.*;
import com.lexiontech.lexpunch.dto.LeaveDtos.*;
import com.lexiontech.lexpunch.repository.*;
import com.lexiontech.lexpunch.security.TenantContext;
import com.lexiontech.lexpunch.security.TenantGuard;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class LeaveService {

    private final LeaveTypeRepository leaveTypeRepository;
    private final LeaveRequestRepository leaveRequestRepository;
    private final EmployeeRepository employeeRepository;
    private final DepartmentRepository departmentRepository;
    private final StorageService storageService;
    private final NotificationService notificationService;
    private final TenantGuard tenantGuard;
    private final AuditService auditService;

    public LeaveService(
        LeaveTypeRepository leaveTypeRepository,
        LeaveRequestRepository leaveRequestRepository,
        EmployeeRepository employeeRepository,
        DepartmentRepository departmentRepository,
        StorageService storageService,
        NotificationService notificationService,
        TenantGuard tenantGuard,
        AuditService auditService
    ) {
        this.leaveTypeRepository = leaveTypeRepository;
        this.leaveRequestRepository = leaveRequestRepository;
        this.employeeRepository = employeeRepository;
        this.departmentRepository = departmentRepository;
        this.storageService = storageService;
        this.notificationService = notificationService;
        this.tenantGuard = tenantGuard;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public List<LeaveTypeDto> listLeaveTypes() {
        UUID companyId = tenantGuard.requireCompanyId();
        return leaveTypeRepository.findByCompanyIdOrderByNameAsc(companyId).stream()
            .map(lt -> new LeaveTypeDto(lt.getId(), lt.getName(), lt.getCode(), lt.isPaid(),
                lt.getAnnualAllowanceDays(), lt.isRequiresDocument(), lt.isActive()))
            .toList();
    }

    @Transactional
    public LeaveTypeDto createLeaveType(LeaveTypeRequest req) {
        UUID companyId = tenantGuard.requireCompanyId();
        String code = req.code().trim().toUpperCase();
        if (leaveTypeRepository.existsByCompanyIdAndCode(companyId, code)) {
            throw new BusinessRuleException("LEAVE_TYPE_EXISTS", "Leave type code already exists.");
        }
        LeaveTypeEntity lt = new LeaveTypeEntity();
        lt.setCompanyId(companyId);
        lt.setName(req.name().trim());
        lt.setCode(code);
        lt.setPaid(req.paid());
        lt.setAnnualAllowanceDays(req.annualAllowanceDays());
        lt.setRequiresDocument(req.requiresDocument());
        lt.setActive(req.active());
        lt = leaveTypeRepository.save(lt);
        return new LeaveTypeDto(lt.getId(), lt.getName(), lt.getCode(), lt.isPaid(),
            lt.getAnnualAllowanceDays(), lt.isRequiresDocument(), lt.isActive());
    }

    @Transactional
    public LeaveTypeDto updateLeaveType(UUID id, LeaveTypeRequest req) {
        UUID companyId = tenantGuard.requireCompanyId();
        LeaveTypeEntity lt = leaveTypeRepository.findByIdAndCompanyId(id, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Leave type not found."));
        lt.setName(req.name().trim());
        lt.setPaid(req.paid());
        lt.setAnnualAllowanceDays(req.annualAllowanceDays());
        lt.setRequiresDocument(req.requiresDocument());
        lt.setActive(req.active());
        lt = leaveTypeRepository.save(lt);
        return new LeaveTypeDto(lt.getId(), lt.getName(), lt.getCode(), lt.isPaid(),
            lt.getAnnualAllowanceDays(), lt.isRequiresDocument(), lt.isActive());
    }

    @Transactional
    public LeaveRequestDto applyLeave(CreateLeaveRequest req, MultipartFile document) {
        UUID companyId = tenantGuard.requireCompanyId();
        UUID employeeId = tenantGuard.requireEmployeeId();

        if (req.endDate().isBefore(req.startDate())) {
            throw new BusinessRuleException(HttpStatus.BAD_REQUEST, "INVALID_DATE_RANGE", "End date cannot be before start date.");
        }

        LeaveTypeEntity lt = leaveTypeRepository.findByIdAndCompanyId(req.leaveTypeId(), companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Leave type not found in company."));

        if (lt.isRequiresDocument() && (document == null || document.isEmpty())) {
            throw new BusinessRuleException("DOCUMENT_REQUIRED", lt.getName() + " requires a supporting document.");
        }

        long daysInclusive = ChronoUnit.DAYS.between(req.startDate(), req.endDate()) + 1;
        BigDecimal totalDays = req.halfDay() && daysInclusive == 1
            ? new BigDecimal("0.5")
            : BigDecimal.valueOf(daysInclusive);

        LeaveRequestEntity lr = new LeaveRequestEntity();
        lr.setCompanyId(companyId);
        lr.setEmployeeId(employeeId);
        lr.setLeaveTypeId(lt.getId());
        lr.setStartDate(req.startDate());
        lr.setEndDate(req.endDate());
        lr.setTotalDays(totalDays);
        lr.setHalfDay(req.halfDay());
        lr.setReason(req.reason().trim());
        lr.setStatus("PENDING");

        if (document != null && !document.isEmpty()) {
            String key = storageService.storePrivateFile("companies/" + companyId + "/leaves/" + employeeId, document);
            lr.setDocumentStorageKey(key);
            lr.setDocumentOriginalName(document.getOriginalFilename());
        }

        lr = leaveRequestRepository.save(lr);
        auditService.record(companyId, "LEAVE_APPLIED", "LEAVE_REQUEST", lr.getId(), null,
            Map.of("leaveType", lt.getCode(), "days", totalDays), req.reason());
        return toDto(lr);
    }

    @Transactional(readOnly = true)
    public PageResponse<LeaveRequestDto> listLeaves(String status, Pageable pageable) {
        UUID companyId = tenantGuard.requireCompanyId();
        if (tenantGuard.hasRole("EMPLOYEE") && !tenantGuard.hasRole("COMPANY_ADMIN")
            && !tenantGuard.hasRole("HR_MANAGER") && !tenantGuard.hasRole("DEPARTMENT_MANAGER")) {
            UUID myEmpId = tenantGuard.requireEmployeeId();
            return PageResponse.from(leaveRequestRepository
                .findByCompanyIdAndEmployeeIdOrderByCreatedAtDesc(companyId, myEmpId, pageable)
                .map(this::toDto));
        }
        if (status != null && !status.isBlank()) {
            return PageResponse.from(leaveRequestRepository
                .findByCompanyIdAndStatusOrderByCreatedAtDesc(companyId, status.toUpperCase(), pageable)
                .map(this::toDto));
        }
        return PageResponse.from(leaveRequestRepository
            .findByCompanyIdOrderByCreatedAtDesc(companyId, pageable)
            .map(this::toDto));
    }

    @Transactional
    public LeaveRequestDto approveLeave(UUID leaveId, String remarks) {
        return transitionLeave(leaveId, "APPROVED", remarks);
    }

    @Transactional
    public LeaveRequestDto rejectLeave(UUID leaveId, String remarks) {
        return transitionLeave(leaveId, "REJECTED", remarks);
    }

    @Transactional
    public LeaveRequestDto cancelLeave(UUID leaveId) {
        UUID companyId = tenantGuard.requireCompanyId();
        UUID myEmpId = tenantGuard.requireEmployeeId();
        LeaveRequestEntity lr = leaveRequestRepository.findByIdAndCompanyId(leaveId, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Leave request not found."));
        if (!myEmpId.equals(lr.getEmployeeId())) {
            throw new BusinessRuleException(HttpStatus.FORBIDDEN, "FORBIDDEN", "You can only cancel your own leave requests.");
        }
        if (!"PENDING".equals(lr.getStatus())) {
            throw new BusinessRuleException("CANNOT_CANCEL", "Only pending leave requests can be cancelled.");
        }
        lr.setStatus("CANCELLED");
        lr.setCancelledAt(Instant.now());
        lr = leaveRequestRepository.save(lr);
        auditService.record(companyId, "LEAVE_CANCELLED", "LEAVE_REQUEST", lr.getId(), null, Map.of("status", "CANCELLED"), null);
        return toDto(lr);
    }

    private LeaveRequestDto transitionLeave(UUID leaveId, String targetStatus, String remarks) {
        UUID companyId = tenantGuard.requireCompanyId();
        LeaveRequestEntity lr = leaveRequestRepository.findByIdAndCompanyId(leaveId, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Leave request not found."));
        if (!"PENDING".equals(lr.getStatus())) {
            throw new BusinessRuleException("LEAVE_ALREADY_PROCESSED", "Leave request is already " + lr.getStatus());
        }

        // Department managers may only approve leaves for their own department / direct reports
        if (tenantGuard.hasRole("DEPARTMENT_MANAGER") && !tenantGuard.hasRole("COMPANY_ADMIN") && !tenantGuard.hasRole("HR_MANAGER")) {
            UUID managerEmpId = tenantGuard.requireEmployeeId();
            EmployeeEntity targetEmp = employeeRepository.findByIdAndCompanyIdAndDeletedAtIsNull(lr.getEmployeeId(), companyId)
                .orElseThrow(() -> new ResourceNotFoundException("Employee not found."));
            boolean isReport = managerEmpId.equals(targetEmp.getReportingManagerId());
            boolean managesDept = targetEmp.getDepartmentId() != null && departmentRepository
                .findByIdAndCompanyIdAndDeletedAtIsNull(targetEmp.getDepartmentId(), companyId)
                .map(d -> managerEmpId.equals(d.getManagerEmployeeId()))
                .orElse(false);
            if (!isReport && !managesDept) {
                throw new BusinessRuleException(HttpStatus.FORBIDDEN, "FORBIDDEN", "Leave request belongs to another department.");
            }
        }

        lr.setStatus(targetStatus);
        lr.setReviewedBy(TenantContext.getUserId());
        lr.setReviewedAt(Instant.now());
        lr.setReviewerRemarks(remarks);
        final LeaveRequestEntity savedLr = leaveRequestRepository.save(lr);

        employeeRepository.findByIdAndCompanyIdAndDeletedAtIsNull(savedLr.getEmployeeId(), companyId).ifPresent(emp ->
            notificationService.sendToEmployeeUser(
                companyId, emp.getUserId(), emp.getId(),
                "Leave Request " + targetStatus,
                "Your leave request (" + savedLr.getStartDate() + " to " + savedLr.getEndDate() + ") has been " + targetStatus.toLowerCase() + ".",
                "LEAVE", "LEAVE_REQUEST", savedLr.getId()
            )
        );

        auditService.record(companyId, "LEAVE_" + targetStatus, "LEAVE_REQUEST", savedLr.getId(),
            Map.of("status", "PENDING"), Map.of("status", targetStatus), remarks);
        return toDto(savedLr);
    }

    @Transactional(readOnly = true)
    public byte[] downloadLeaveDocument(UUID leaveId) {
        UUID companyId = tenantGuard.requireCompanyId();
        LeaveRequestEntity lr = leaveRequestRepository.findByIdAndCompanyId(leaveId, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Leave request not found."));
        if (lr.getDocumentStorageKey() == null) {
            throw new ResourceNotFoundException("No supporting document attached.");
        }
        return storageService.readPrivateFile(lr.getDocumentStorageKey());
    }

    private LeaveRequestDto toDto(LeaveRequestEntity lr) {
        EmployeeEntity emp = employeeRepository.findByIdAndCompanyIdAndDeletedAtIsNull(lr.getEmployeeId(), lr.getCompanyId()).orElse(null);
        String deptName = emp != null && emp.getDepartmentId() != null
            ? departmentRepository.findByIdAndCompanyIdAndDeletedAtIsNull(emp.getDepartmentId(), lr.getCompanyId()).map(DepartmentEntity::getName).orElse(null)
            : null;
        LeaveTypeEntity lt = leaveTypeRepository.findByIdAndCompanyId(lr.getLeaveTypeId(), lr.getCompanyId()).orElse(null);

        return new LeaveRequestDto(
            lr.getId(), lr.getCompanyId(), lr.getEmployeeId(),
            emp != null ? emp.getEmployeeCode() : null,
            emp != null ? emp.getFullName() : "Unknown",
            deptName, lr.getLeaveTypeId(),
            lt != null ? lt.getName() : null,
            lt != null ? lt.getCode() : null,
            lr.getStartDate(), lr.getEndDate(), lr.getTotalDays(), lr.isHalfDay(),
            lr.getReason(), lr.getDocumentStorageKey() != null, lr.getDocumentOriginalName(),
            lr.getStatus(), lr.getReviewedBy(), lr.getReviewedAt(), lr.getReviewerRemarks(), lr.getCreatedAt()
        );
    }
}
