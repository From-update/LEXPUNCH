package com.lexiontech.lexpunch.controller;

import com.lexiontech.lexpunch.common.ApiResponse;
import com.lexiontech.lexpunch.common.PageResponse;
import com.lexiontech.lexpunch.dto.AttendanceDtos.*;
import com.lexiontech.lexpunch.service.AttendanceService;
import com.lexiontech.lexpunch.service.ReportService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.PageRequest;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/attendance")
@Tag(name = "Attendance", description = "Verified check-in, check-out, breaks, offline sync, exceptions, and manual corrections")
public class AttendanceController {

    private final AttendanceService attendanceService;
    private final ReportService reportService;

    public AttendanceController(AttendanceService attendanceService, ReportService reportService) {
        this.attendanceService = attendanceService;
        this.reportService = reportService;
    }

    @PostMapping("/check-in")
    @PreAuthorize("hasAuthority('PERM_ATTENDANCE_PUNCH')")
    public ApiResponse<PunchResponseDto> checkIn(@Valid @RequestBody PunchRequest request) {
        return ApiResponse.ok("Check-in processed", attendanceService.checkIn(request));
    }

    @PostMapping("/check-out")
    @PreAuthorize("hasAuthority('PERM_ATTENDANCE_PUNCH')")
    public ApiResponse<PunchResponseDto> checkOut(@Valid @RequestBody PunchRequest request) {
        return ApiResponse.ok("Check-out processed", attendanceService.checkOut(request));
    }

    @PostMapping("/break")
    @PreAuthorize("hasAuthority('PERM_ATTENDANCE_PUNCH')")
    public ApiResponse<PunchResponseDto> recordBreak(@Valid @RequestBody BreakRequest request) {
        return ApiResponse.ok("Break recorded", attendanceService.recordBreak(request));
    }

    @PostMapping("/offline-sync")
    @PreAuthorize("hasAuthority('PERM_ATTENDANCE_PUNCH')")
    public ApiResponse<List<OfflineSyncItemResult>> syncOffline(@Valid @RequestBody OfflineSyncRequest request) {
        return ApiResponse.ok("Offline punches synchronized", attendanceService.syncOfflinePunches(request));
    }

    @PostMapping("/manual-request")
    @PreAuthorize("hasAuthority('PERM_ATTENDANCE_PUNCH')")
    public ApiResponse<AttendanceExceptionDto> manualRequest(@Valid @RequestBody ManualAttendanceRequest request) {
        return ApiResponse.ok("Manual attendance request submitted", attendanceService.submitManualAttendanceRequest(request));
    }

    @GetMapping("/me")
    @PreAuthorize("hasAuthority('PERM_ATTENDANCE_PUNCH')")
    public ApiResponse<EmployeeAttendanceDashboardDto> myDashboard() {
        return ApiResponse.ok(attendanceService.getMyDashboard());
    }

    @GetMapping("/history")
    @PreAuthorize("hasAnyAuthority('PERM_ATTENDANCE_PUNCH','PERM_ATTENDANCE_READ')")
    public ApiResponse<PageResponse<AttendanceSummaryDto>> history(
        @RequestParam(required = false) UUID employeeId,
        @RequestParam(required = false) UUID branchId,
        @RequestParam(required = false) UUID departmentId,
        @RequestParam(required = false) String status,
        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
        @RequestParam(required = false) String search,
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "30") int size
    ) {
        return ApiResponse.ok(attendanceService.searchAttendance(
            employeeId, branchId, departmentId, status, fromDate, toDate, search, PageRequest.of(page, size)
        ));
    }

    @GetMapping("/punches")
    @PreAuthorize("hasAuthority('PERM_ATTENDANCE_READ')")
    public ApiResponse<PageResponse<AttendancePunchDto>> listPunches(
        @RequestParam(required = false) UUID employeeId,
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "30") int size
    ) {
        return ApiResponse.ok(attendanceService.listPunches(employeeId, PageRequest.of(page, size)));
    }

    @GetMapping("/exceptions")
    @PreAuthorize("hasAnyAuthority('PERM_ATTENDANCE_PUNCH','PERM_ATTENDANCE_READ')")
    public ApiResponse<PageResponse<AttendanceExceptionDto>> listExceptions(
        @RequestParam(required = false) String status,
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "30") int size
    ) {
        return ApiResponse.ok(attendanceService.listExceptions(status, PageRequest.of(page, size)));
    }

    @PatchMapping("/exceptions/{id}/review")
    @PreAuthorize("hasAuthority('PERM_ATTENDANCE_CORRECT')")
    public ApiResponse<AttendanceExceptionDto> reviewException(
        @PathVariable UUID id,
        @Valid @RequestBody ExceptionReviewRequest request
    ) {
        return ApiResponse.ok("Exception reviewed", attendanceService.reviewException(id, request));
    }

    @PostMapping("/{id}/correct")
    @PreAuthorize("hasAuthority('PERM_ATTENDANCE_CORRECT')")
    public ApiResponse<AttendanceSummaryDto> correctAttendance(
        @PathVariable UUID id,
        @Valid @RequestBody AttendanceCorrectionRequest request
    ) {
        return ApiResponse.ok("Attendance corrected with audit history", attendanceService.correctAttendance(id, request));
    }

    @GetMapping("/reports")
    @PreAuthorize("hasAuthority('PERM_REPORTS_READ')")
    public ApiResponse<List<AttendanceSummaryDto>> attendanceReports(
        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date
    ) {
        return ApiResponse.ok(reportService.getDailyReport(date));
    }
}
