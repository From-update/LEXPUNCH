package com.lexiontech.lexpunch.dto;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class PayrollDtos {

    private PayrollDtos() {}

    public record PayrollConfigDto(
        boolean pfEnabled,
        boolean esiEnabled,
        BigDecimal pfEmployeeRate,
        BigDecimal pfEmployerRate,
        BigDecimal esiEmployeeRate,
        BigDecimal esiEmployerRate,
        BigDecimal basicSalaryPct
    ) {}

    public record UpdatePayrollConfigRequest(
        boolean pfEnabled,
        boolean esiEnabled,
        @NotNull @DecimalMin("0.00") @DecimalMax("25.00") BigDecimal pfEmployeeRate,
        @NotNull @DecimalMin("0.00") @DecimalMax("25.00") BigDecimal pfEmployerRate,
        @NotNull @DecimalMin("0.00") @DecimalMax("10.00") BigDecimal esiEmployeeRate,
        @NotNull @DecimalMin("0.00") @DecimalMax("10.00") BigDecimal esiEmployerRate,
        @NotNull @DecimalMin("20.00") @DecimalMax("80.00") BigDecimal basicSalaryPct
    ) {}

    public record UpdateEmployeeCompensationRequest(
        @NotNull @DecimalMin("0.00") BigDecimal annualCtcInr,
        boolean pfApplicable,
        boolean esiApplicable
    ) {}

    public record CalculatePayrollRequest(
        @NotBlank @Pattern(regexp = "^\\d{4}-(0[1-9]|1[0-2])$", message = "payMonth must use YYYY-MM format") String payMonth,
        boolean prorateByAttendance
    ) {}

    public record PayrollStatusUpdateRequest(
        @NotBlank String status
    ) {}

    public record PayrollRecordDto(
        UUID id,
        UUID employeeId,
        String employeeCode,
        String employeeName,
        String departmentName,
        String payMonth,
        int workingDays,
        BigDecimal presentDays,
        BigDecimal paidLeaveDays,
        BigDecimal annualCtcInr,
        BigDecimal monthlyCtcInr,
        BigDecimal basicPayInr,
        BigDecimal hraInr,
        BigDecimal specialAllowanceInr,
        BigDecimal grossEarningsInr,
        BigDecimal pfEmployeeInr,
        BigDecimal pfEmployerInr,
        BigDecimal esiEmployeeInr,
        BigDecimal esiEmployerInr,
        BigDecimal totalDeductionsInr,
        BigDecimal netTakeHomeInr,
        String status,
        Instant updatedAt
    ) {}

    public record PayrollMonthSummaryDto(
        String payMonth,
        PayrollConfigDto config,
        int employeeCount,
        BigDecimal totalMonthlyCtcInr,
        BigDecimal totalGrossEarningsInr,
        BigDecimal totalPfEmployeeInr,
        BigDecimal totalPfEmployerInr,
        BigDecimal totalEsiEmployeeInr,
        BigDecimal totalEsiEmployerInr,
        BigDecimal totalDeductionsInr,
        BigDecimal totalNetTakeHomeInr,
        List<PayrollRecordDto> records
    ) {}
}
