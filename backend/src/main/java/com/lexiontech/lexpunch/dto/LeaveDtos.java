package com.lexiontech.lexpunch.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public final class LeaveDtos {

    public record LeaveTypeRequest(
        @NotBlank String name,
        @NotBlank String code,
        boolean paid,
        int annualAllowanceDays,
        boolean requiresDocument,
        boolean active
    ) {}

    public record LeaveTypeDto(
        UUID id,
        String name,
        String code,
        boolean paid,
        int annualAllowanceDays,
        boolean requiresDocument,
        boolean active
    ) {}

    public record CreateLeaveRequest(
        @NotNull UUID leaveTypeId,
        @NotNull LocalDate startDate,
        @NotNull LocalDate endDate,
        boolean halfDay,
        @NotBlank String reason
    ) {}

    public record ReviewLeaveRequest(
        String remarks
    ) {}

    public record LeaveRequestDto(
        UUID id,
        UUID companyId,
        UUID employeeId,
        String employeeCode,
        String employeeName,
        String departmentName,
        UUID leaveTypeId,
        String leaveTypeName,
        String leaveTypeCode,
        LocalDate startDate,
        LocalDate endDate,
        BigDecimal totalDays,
        boolean halfDay,
        String reason,
        boolean hasDocument,
        String documentOriginalName,
        String status,
        UUID reviewedBy,
        Instant reviewedAt,
        String reviewerRemarks,
        Instant createdAt
    ) {}
}
