package com.lexiontech.lexpunch.controller;

import com.lexiontech.lexpunch.common.ApiResponse;
import com.lexiontech.lexpunch.dto.OrganizationDtos.EmployeeDto;
import com.lexiontech.lexpunch.dto.PayrollDtos.*;
import com.lexiontech.lexpunch.service.PayrollService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.YearMonth;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/payroll")
@Tag(name = "Payroll", description = "Company PF/ESI settings, employee CTC, monthly payroll calculation & Excel export")
public class PayrollController {

    private final PayrollService payrollService;

    public PayrollController(PayrollService payrollService) {
        this.payrollService = payrollService;
    }

    @GetMapping("/config")
    @PreAuthorize("hasAnyRole('COMPANY_ADMIN','HR_MANAGER') or hasAuthority('PERM_REPORTS_READ')")
    public ApiResponse<PayrollConfigDto> getConfig() {
        return ApiResponse.ok(payrollService.getCompanyConfig());
    }

    @PutMapping("/config")
    @PreAuthorize("hasAnyRole('COMPANY_ADMIN','HR_MANAGER') or hasAuthority('PERM_COMPANY_SETTINGS_MANAGE')")
    public ApiResponse<PayrollConfigDto> updateConfig(@Valid @RequestBody UpdatePayrollConfigRequest request) {
        return ApiResponse.ok("Payroll PF/ESI settings updated", payrollService.updateCompanyConfig(request));
    }

    @PutMapping("/employees/{employeeId}/compensation")
    @PreAuthorize("hasAnyRole('COMPANY_ADMIN','HR_MANAGER') or hasAuthority('PERM_EMPLOYEE_WRITE')")
    public ApiResponse<EmployeeDto> updateEmployeeCompensation(
        @PathVariable UUID employeeId,
        @Valid @RequestBody UpdateEmployeeCompensationRequest request
    ) {
        return ApiResponse.ok("Employee CTC & statutory settings updated", payrollService.updateEmployeeCompensation(employeeId, request));
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('COMPANY_ADMIN','HR_MANAGER') or hasAuthority('PERM_REPORTS_READ')")
    public ApiResponse<PayrollMonthSummaryDto> getPayroll(@RequestParam(required = false) String month) {
        String target = (month != null && !month.isBlank()) ? month.trim() : YearMonth.now().toString();
        return ApiResponse.ok(payrollService.getPayrollForMonth(target));
    }

    @PostMapping("/calculate")
    @PreAuthorize("hasAnyRole('COMPANY_ADMIN','HR_MANAGER') or hasAuthority('PERM_EMPLOYEE_WRITE')")
    public ApiResponse<PayrollMonthSummaryDto> calculate(@Valid @RequestBody CalculatePayrollRequest request) {
        return ApiResponse.ok("Monthly payroll calculated", payrollService.calculatePayroll(request));
    }

    @PatchMapping("/{recordId}/status")
    @PreAuthorize("hasAnyRole('COMPANY_ADMIN','HR_MANAGER') or hasAuthority('PERM_EMPLOYEE_WRITE')")
    public ApiResponse<PayrollRecordDto> updateStatus(
        @PathVariable UUID recordId,
        @Valid @RequestBody PayrollStatusUpdateRequest request
    ) {
        return ApiResponse.ok("Payroll status updated", payrollService.updateStatus(recordId, request.status()));
    }

    @GetMapping("/export")
    @PreAuthorize("hasAnyRole('COMPANY_ADMIN','HR_MANAGER') or hasAuthority('PERM_REPORTS_EXPORT')")
    public ResponseEntity<byte[]> exportPayroll(@RequestParam(required = false) String month) {
        String target = (month != null && !month.isBlank()) ? month.trim() : YearMonth.now().toString();
        byte[] xlsx = payrollService.exportPayrollExcel(target);
        return ResponseEntity.ok()
            .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=lexpunch-payroll-" + target + ".xlsx")
            .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
            .body(xlsx);
    }
}
