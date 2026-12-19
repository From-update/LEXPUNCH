package com.lexiontech.lexpunch.controller;

import com.lexiontech.lexpunch.common.ApiResponse;
import com.lexiontech.lexpunch.common.PageResponse;
import com.lexiontech.lexpunch.dto.BiometricDtos.*;
import com.lexiontech.lexpunch.dto.OrganizationDtos.*;
import com.lexiontech.lexpunch.service.EmployeeService;
import com.lexiontech.lexpunch.service.FaceBiometricService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "Employees & Devices", description = "Employee lifecycle, profile updates, and mobile device registration")
public class EmployeeController {

    private final EmployeeService employeeService;
    private final FaceBiometricService faceBiometricService;

    public EmployeeController(EmployeeService employeeService, FaceBiometricService faceBiometricService) {
        this.employeeService = employeeService;
        this.faceBiometricService = faceBiometricService;
    }

    @GetMapping("/employees")
    @PreAuthorize("hasAuthority('PERM_EMPLOYEE_READ')")
    public ApiResponse<PageResponse<EmployeeDto>> listEmployees(
        @RequestParam(required = false) UUID branchId,
        @RequestParam(required = false) UUID departmentId,
        @RequestParam(required = false) String status,
        @RequestParam(required = false) String search,
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "20") int size
    ) {
        return ApiResponse.ok(employeeService.listEmployees(
            branchId, departmentId, status, search,
            PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"))
        ));
    }

    @PostMapping("/employees")
    @PreAuthorize("hasAuthority('PERM_EMPLOYEE_WRITE')")
    public ApiResponse<EmployeeDto> createEmployee(@Valid @RequestBody CreateEmployeeRequest req, HttpServletRequest httpReq) {
        return ApiResponse.ok("Employee created", employeeService.createEmployee(req, httpReq.getRemoteAddr()));
    }

    @GetMapping("/employees/{id}")
    @PreAuthorize("hasAuthority('PERM_EMPLOYEE_READ')")
    public ApiResponse<EmployeeDto> getEmployee(@PathVariable UUID id) {
        return ApiResponse.ok(employeeService.getEmployee(id));
    }

    @PutMapping("/employees/{id}")
    @PreAuthorize("hasAuthority('PERM_EMPLOYEE_WRITE')")
    public ApiResponse<EmployeeDto> updateEmployee(
        @PathVariable UUID id,
        @Valid @RequestBody UpdateEmployeeRequest req,
        HttpServletRequest httpReq
    ) {
        return ApiResponse.ok("Employee updated", employeeService.updateEmployee(id, req, httpReq.getRemoteAddr()));
    }

    @PatchMapping("/employees/me")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<EmployeeDto> updateOwnProfile(@Valid @RequestBody UpdateOwnProfileRequest req) {
        return ApiResponse.ok("Profile updated", employeeService.updateOwnProfile(req));
    }

    @DeleteMapping("/employees/{id}")
    @PreAuthorize("hasAuthority('PERM_EMPLOYEE_WRITE')")
    public ApiResponse<Void> deleteEmployee(@PathVariable UUID id) {
        employeeService.deleteEmployee(id);
        return ApiResponse.ok("Employee deactivated", null);
    }

    @PostMapping("/employees/{id}/face-verify")
    @PreAuthorize("hasAuthority('PERM_EMPLOYEE_WRITE')")
    public ApiResponse<FaceVerificationResultDto> verifyEmployeeFace(
        @PathVariable UUID id,
        @Valid @RequestBody VerifyFaceRequest req
    ) {
        return ApiResponse.ok(faceBiometricService.verifyEmployeeByAdmin(id, req));
    }

    @PostMapping("/devices/register")
    @PreAuthorize("hasAuthority('PERM_ATTENDANCE_PUNCH')")
    public ApiResponse<DeviceDto> registerDevice(@Valid @RequestBody DeviceRegisterRequest req) {
        return ApiResponse.ok("Device registered", faceBiometricService.registerDevice(req));
    }
}
