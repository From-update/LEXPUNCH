package com.lexiontech.lexpunch.dto;

import java.time.LocalDate;
import java.util.List;

public final class ReportDtos {

    public record DashboardOverviewDto(
        long totalEmployees,
        long presentToday,
        long absentToday,
        long lateArrivalsToday,
        long onLeaveToday,
        long currentlyWorking,
        double attendancePercentage,
        List<TrendPointDto> weeklyTrend,
        List<DepartmentStatDto> departmentBreakdown,
        List<BranchStatDto> branchBreakdown
    ) {}

    public record TrendPointDto(
        LocalDate date,
        long present,
        long late,
        long absent,
        long onLeave
    ) {}

    public record DepartmentStatDto(
        String departmentName,
        long totalEmployees,
        long presentCount,
        long lateCount,
        double attendanceRate
    ) {}

    public record BranchStatDto(
        String branchName,
        long totalEmployees,
        long presentCount,
        long lateCount,
        double attendanceRate
    ) {}

    public record MonthlyEmployeeReportRow(
        String employeeCode,
        String employeeName,
        String departmentName,
        String branchName,
        long presentDays,
        long lateDays,
        long halfDays,
        long absentDays,
        long leaveDays,
        long totalWorkMinutes,
        long totalOvertimeMinutes
    ) {}
}
