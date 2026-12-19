package com.lexiontech.lexpunch.controller;

import com.lexiontech.lexpunch.common.ApiResponse;
import com.lexiontech.lexpunch.dto.AttendanceDtos.AttendanceSummaryDto;
import com.lexiontech.lexpunch.dto.ReportDtos.*;
import com.lexiontech.lexpunch.service.ReportService;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/v1/reports")
@Tag(name = "Reports & Analytics", description = "Dashboard KPIs, daily/monthly/department/branch analytics, and Excel/PDF export")
public class ReportController {

    private final ReportService reportService;

    public ReportController(ReportService reportService) {
        this.reportService = reportService;
    }

    @GetMapping("/overview")
    @PreAuthorize("hasAuthority('PERM_REPORTS_READ')")
    public ApiResponse<DashboardOverviewDto> overview(
        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date
    ) {
        return ApiResponse.ok(reportService.getOverview(date));
    }

    @GetMapping("/daily")
    @PreAuthorize("hasAuthority('PERM_REPORTS_READ')")
    public ApiResponse<List<AttendanceSummaryDto>> daily(
        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date
    ) {
        return ApiResponse.ok(reportService.getDailyReport(date));
    }

    @GetMapping("/monthly")
    @PreAuthorize("hasAuthority('PERM_REPORTS_READ')")
    public ApiResponse<List<MonthlyEmployeeReportRow>> monthly(
        @RequestParam(defaultValue = "2026") int year,
        @RequestParam(defaultValue = "12") int month
    ) {
        return ApiResponse.ok(reportService.getMonthlyReport(year, month));
    }

    @GetMapping("/department")
    @PreAuthorize("hasAuthority('PERM_REPORTS_READ')")
    public ApiResponse<List<DepartmentStatDto>> department(
        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date
    ) {
        return ApiResponse.ok(reportService.getOverview(date).departmentBreakdown());
    }

    @GetMapping("/branch")
    @PreAuthorize("hasAuthority('PERM_REPORTS_READ')")
    public ApiResponse<List<BranchStatDto>> branch(
        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date
    ) {
        return ApiResponse.ok(reportService.getOverview(date).branchBreakdown());
    }

    @GetMapping("/export")
    @PreAuthorize("hasAuthority('PERM_REPORTS_EXPORT')")
    public ResponseEntity<byte[]> export(
        @RequestParam(defaultValue = "xlsx") String format,
        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate
    ) {
        if ("pdf".equalsIgnoreCase(format)) {
            byte[] pdf = reportService.exportAttendancePdf(fromDate, toDate);
            return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=lexpunch-attendance.pdf")
                .contentType(MediaType.APPLICATION_PDF)
                .body(pdf);
        }
        byte[] xlsx = reportService.exportAttendanceExcel(fromDate, toDate);
        return ResponseEntity.ok()
            .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=lexpunch-attendance.xlsx")
            .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
            .body(xlsx);
    }
}
