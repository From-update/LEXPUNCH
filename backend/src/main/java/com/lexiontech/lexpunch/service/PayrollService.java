package com.lexiontech.lexpunch.service;

import com.lexiontech.lexpunch.common.BusinessRuleException;
import com.lexiontech.lexpunch.common.ResourceNotFoundException;
import com.lexiontech.lexpunch.domain.*;
import com.lexiontech.lexpunch.dto.OrganizationDtos.EmployeeDto;
import com.lexiontech.lexpunch.dto.PayrollDtos.*;
import com.lexiontech.lexpunch.repository.*;
import com.lexiontech.lexpunch.security.TenantContext;
import com.lexiontech.lexpunch.security.TenantGuard;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class PayrollService {

    private static final BigDecimal HUNDRED = new BigDecimal("100");
    private static final BigDecimal TWELVE = new BigDecimal("12");
    private static final BigDecimal HRA_OF_BASIC_RATE = new BigDecimal("0.40");
    private static final BigDecimal ESI_WAGE_CEILING_INR = new BigDecimal("21000.00");

    private final CompanyRepository companyRepository;
    private final EmployeeRepository employeeRepository;
    private final DepartmentRepository departmentRepository;
    private final AttendanceRepository attendanceRepository;
    private final LeaveRequestRepository leaveRequestRepository;
    private final LeaveTypeRepository leaveTypeRepository;
    private final HolidayRepository holidayRepository;
    private final PayrollRecordRepository payrollRecordRepository;
    private final EmployeeService employeeService;
    private final TenantGuard tenantGuard;
    private final AuditService auditService;

    public PayrollService(
        CompanyRepository companyRepository,
        EmployeeRepository employeeRepository,
        DepartmentRepository departmentRepository,
        AttendanceRepository attendanceRepository,
        LeaveRequestRepository leaveRequestRepository,
        LeaveTypeRepository leaveTypeRepository,
        HolidayRepository holidayRepository,
        PayrollRecordRepository payrollRecordRepository,
        EmployeeService employeeService,
        TenantGuard tenantGuard,
        AuditService auditService
    ) {
        this.companyRepository = companyRepository;
        this.employeeRepository = employeeRepository;
        this.departmentRepository = departmentRepository;
        this.attendanceRepository = attendanceRepository;
        this.leaveRequestRepository = leaveRequestRepository;
        this.leaveTypeRepository = leaveTypeRepository;
        this.holidayRepository = holidayRepository;
        this.payrollRecordRepository = payrollRecordRepository;
        this.employeeService = employeeService;
        this.tenantGuard = tenantGuard;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public PayrollConfigDto getCompanyConfig() {
        UUID companyId = tenantGuard.requireCompanyId();
        CompanyEntity company = companyRepository.findByIdAndDeletedAtIsNull(companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Company not found."));
        return toConfigDto(company);
    }

    @Transactional
    public PayrollConfigDto updateCompanyConfig(UpdatePayrollConfigRequest req) {
        UUID companyId = tenantGuard.requireCompanyId();
        CompanyEntity company = companyRepository.findByIdAndDeletedAtIsNull(companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Company not found."));

        company.setPfEnabled(req.pfEnabled());
        company.setEsiEnabled(req.esiEnabled());
        company.setPfEmployeeRate(req.pfEmployeeRate().setScale(2, RoundingMode.HALF_UP));
        company.setPfEmployerRate(req.pfEmployerRate().setScale(2, RoundingMode.HALF_UP));
        company.setEsiEmployeeRate(req.esiEmployeeRate().setScale(2, RoundingMode.HALF_UP));
        company.setEsiEmployerRate(req.esiEmployerRate().setScale(2, RoundingMode.HALF_UP));
        company.setBasicSalaryPct(req.basicSalaryPct().setScale(2, RoundingMode.HALF_UP));
        company = companyRepository.save(company);

        auditService.record(
            companyId,
            "PAYROLL_CONFIG_UPDATED",
            "COMPANY",
            companyId,
            null,
            Map.of(
                "pfEnabled", company.isPfEnabled(),
                "esiEnabled", company.isEsiEnabled(),
                "basicSalaryPct", company.getBasicSalaryPct().toString()
            ),
            "Updated company PF, ESI & Basic pay configuration"
        );
        return toConfigDto(company);
    }

    @Transactional
    public EmployeeDto updateEmployeeCompensation(UUID employeeId, UpdateEmployeeCompensationRequest req) {
        UUID companyId = tenantGuard.requireCompanyId();
        EmployeeEntity emp = employeeRepository.findByIdAndCompanyIdAndDeletedAtIsNull(employeeId, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Employee not found."));
        emp.setAnnualCtcInr(req.annualCtcInr().setScale(2, RoundingMode.HALF_UP));
        emp.setPfApplicable(req.pfApplicable());
        emp.setEsiApplicable(req.esiApplicable());
        emp = employeeRepository.save(emp);

        auditService.record(
            companyId,
            "EMPLOYEE_COMPENSATION_UPDATED",
            "EMPLOYEE",
            emp.getId(),
            null,
            Map.of(
                "annualCtcInr", emp.getAnnualCtcInr().toString(),
                "pfApplicable", emp.isPfApplicable(),
                "esiApplicable", emp.isEsiApplicable()
            ),
            "Updated employee CTC & statutory applicability"
        );
        return employeeService.toDto(emp);
    }

    @Transactional(readOnly = true)
    public PayrollMonthSummaryDto getPayrollForMonth(String payMonth) {
        UUID companyId = tenantGuard.requireCompanyId();
        String normalizedMonth = parseYearMonth(payMonth).toString();
        CompanyEntity company = companyRepository.findByIdAndDeletedAtIsNull(companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Company not found."));

        List<PayrollRecordEntity> entities = payrollRecordRepository
            .findByCompanyIdAndPayMonthOrderByCreatedAtAsc(companyId, normalizedMonth);
        return buildSummary(company, normalizedMonth, entities);
    }

    @Transactional
    public PayrollMonthSummaryDto calculatePayroll(CalculatePayrollRequest req) {
        UUID companyId = tenantGuard.requireCompanyId();
        YearMonth ym = parseYearMonth(req.payMonth());
        String normalizedMonth = ym.toString();

        CompanyEntity company = companyRepository.findByIdAndDeletedAtIsNull(companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Company not found."));

        LocalDate start = ym.atDay(1);
        LocalDate end = ym.atEndOfMonth();

        Set<LocalDate> holidayDates = holidayRepository.findByCompanyIdOrderByHolidayDateAsc(companyId).stream()
            .map(HolidayEntity::getHolidayDate)
            .filter(d -> !d.isBefore(start) && !d.isAfter(end))
            .collect(Collectors.toSet());

        int workingDays = countWorkingDays(start, end, holidayDates);

        List<EmployeeEntity> employees = employeeRepository
            .findByCompanyIdAndStatusAndDeletedAtIsNull(companyId, "ACTIVE");
        List<AttendanceEntity> attendanceRows = attendanceRepository
            .findByCompanyIdAndAttendanceDateBetween(companyId, start, end);
        Map<UUID, List<AttendanceEntity>> attendanceByEmp = attendanceRows.stream()
            .collect(Collectors.groupingBy(AttendanceEntity::getEmployeeId));

        Set<UUID> paidLeaveTypeIds = leaveTypeRepository.findByCompanyIdOrderByNameAsc(companyId).stream()
            .filter(LeaveTypeEntity::isPaid)
            .map(LeaveTypeEntity::getId)
            .collect(Collectors.toSet());

        Map<UUID, List<LeaveRequestEntity>> approvedPaidLeavesByEmp = leaveRequestRepository
            .findCompanyApprovedLeavesOverlapping(companyId, start, end).stream()
            .filter(lr -> paidLeaveTypeIds.contains(lr.getLeaveTypeId()))
            .collect(Collectors.groupingBy(LeaveRequestEntity::getEmployeeId));

        UUID actorId = TenantContext.getUserId();
        List<PayrollRecordEntity> saved = new ArrayList<>();

        for (EmployeeEntity emp : employees) {
            PayrollRecordEntity existing = payrollRecordRepository
                .findByCompanyIdAndEmployeeIdAndPayMonth(companyId, emp.getId(), normalizedMonth)
                .orElse(null);

            if (existing != null && "PAID".equalsIgnoreCase(existing.getStatus())) {
                saved.add(existing);
                continue;
            }

            List<AttendanceEntity> empAttendance = attendanceByEmp.getOrDefault(emp.getId(), List.of());
            Set<LocalDate> workedDates = new HashSet<>();
            BigDecimal presentDays = BigDecimal.ZERO;
            for (AttendanceEntity row : empAttendance) {
                if ("PRESENT".equals(row.getStatus()) || "LATE".equals(row.getStatus())) {
                    presentDays = presentDays.add(BigDecimal.ONE);
                    workedDates.add(row.getAttendanceDate());
                } else if ("HALF_DAY".equals(row.getStatus())) {
                    presentDays = presentDays.add(new BigDecimal("0.50"));
                    workedDates.add(row.getAttendanceDate());
                }
            }

            BigDecimal paidLeaveDays = countPaidLeaveDays(
                approvedPaidLeavesByEmp.getOrDefault(emp.getId(), List.of()),
                start,
                end,
                holidayDates,
                workedDates
            );

            BigDecimal totalPayableDays = presentDays.add(paidLeaveDays)
                .min(BigDecimal.valueOf(workingDays));

            BigDecimal payFactor = req.prorateByAttendance()
                ? totalPayableDays.divide(BigDecimal.valueOf(workingDays), 6, RoundingMode.HALF_UP)
                : BigDecimal.ONE;

            PayrollRecordEntity rec = existing != null ? existing : new PayrollRecordEntity();
            rec.setCompanyId(companyId);
            rec.setEmployeeId(emp.getId());
            rec.setPayMonth(normalizedMonth);
            rec.setWorkingDays(workingDays);
            rec.setPresentDays(presentDays.setScale(2, RoundingMode.HALF_UP));
            rec.setPaidLeaveDays(paidLeaveDays.setScale(2, RoundingMode.HALF_UP));
            applySalaryBreakdown(rec, company, emp, payFactor);
            rec.setStatus("DRAFT");
            rec.setGeneratedBy(actorId);
            saved.add(payrollRecordRepository.save(rec));
        }

        auditService.record(
            companyId,
            "PAYROLL_CALCULATED",
            "PAYROLL",
            companyId,
            null,
            Map.of(
                "payMonth", normalizedMonth,
                "prorateByAttendance", req.prorateByAttendance(),
                "employeeCount", saved.size()
            ),
            "Calculated monthly payroll with CTC, PF & ESI breakdown"
        );

        return buildSummary(company, normalizedMonth, saved);
    }

    @Transactional
    public PayrollRecordDto updateStatus(UUID recordId, String status) {
        UUID companyId = tenantGuard.requireCompanyId();
        PayrollRecordEntity rec = payrollRecordRepository.findByIdAndCompanyId(recordId, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Payroll record not found."));

        String next = status == null ? "" : status.trim().toUpperCase();
        if (!List.of("DRAFT", "PROCESSED", "PAID").contains(next)) {
            throw new BusinessRuleException("INVALID_PAYROLL_STATUS", "Unsupported payroll status: " + status);
        }

        String prev = rec.getStatus();
        rec.setStatus(next);
        rec = payrollRecordRepository.save(rec);

        auditService.record(
            companyId,
            "PAYROLL_STATUS_UPDATED",
            "PAYROLL",
            rec.getId(),
            Map.of("status", prev),
            Map.of("status", next),
            "Updated payroll status for month " + rec.getPayMonth()
        );

        Map<UUID, String> deptNames = departmentRepository.findByCompanyIdAndDeletedAtIsNullOrderByNameAsc(companyId)
            .stream().collect(Collectors.toMap(DepartmentEntity::getId, DepartmentEntity::getName));
        EmployeeEntity emp = employeeRepository.findByIdAndCompanyIdAndDeletedAtIsNull(rec.getEmployeeId(), companyId)
            .orElse(null);
        return toRecordDto(rec, emp, deptNames);
    }

    @Transactional(readOnly = true)
    public byte[] exportPayrollExcel(String payMonth) {
        PayrollMonthSummaryDto summary = getPayrollForMonth(payMonth);
        try (Workbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = wb.createSheet("LexPunch Payroll " + summary.payMonth());
            String[] cols = {
                "Pay Month", "Emp Code", "Employee Name", "Department", "Working Days",
                "Present Days", "Paid Leaves", "Annual CTC (INR)", "Monthly CTC (INR)",
                "Basic (INR)", "HRA (INR)", "Special Allowance (INR)", "Gross Earnings (INR)",
                "PF Employee (INR)", "PF Employer (INR)", "ESI Employee (INR)", "ESI Employer (INR)",
                "Total Deductions (INR)", "Net Take Home (INR)", "Status"
            };
            Row header = sheet.createRow(0);
            for (int i = 0; i < cols.length; i++) {
                header.createCell(i).setCellValue(cols[i]);
            }

            int rIdx = 1;
            for (PayrollRecordDto r : summary.records()) {
                Row row = sheet.createRow(rIdx++);
                row.createCell(0).setCellValue(r.payMonth());
                row.createCell(1).setCellValue(r.employeeCode());
                row.createCell(2).setCellValue(r.employeeName());
                row.createCell(3).setCellValue(r.departmentName());
                row.createCell(4).setCellValue(r.workingDays());
                row.createCell(5).setCellValue(r.presentDays().doubleValue());
                row.createCell(6).setCellValue(r.paidLeaveDays().doubleValue());
                row.createCell(7).setCellValue(r.annualCtcInr().doubleValue());
                row.createCell(8).setCellValue(r.monthlyCtcInr().doubleValue());
                row.createCell(9).setCellValue(r.basicPayInr().doubleValue());
                row.createCell(10).setCellValue(r.hraInr().doubleValue());
                row.createCell(11).setCellValue(r.specialAllowanceInr().doubleValue());
                row.createCell(12).setCellValue(r.grossEarningsInr().doubleValue());
                row.createCell(13).setCellValue(r.pfEmployeeInr().doubleValue());
                row.createCell(14).setCellValue(r.pfEmployerInr().doubleValue());
                row.createCell(15).setCellValue(r.esiEmployeeInr().doubleValue());
                row.createCell(16).setCellValue(r.esiEmployerInr().doubleValue());
                row.createCell(17).setCellValue(r.totalDeductionsInr().doubleValue());
                row.createCell(18).setCellValue(r.netTakeHomeInr().doubleValue());
                row.createCell(19).setCellValue(r.status());
            }

            wb.write(out);
            return out.toByteArray();
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to generate Payroll Excel export", ex);
        }
    }

    private void applySalaryBreakdown(
        PayrollRecordEntity rec,
        CompanyEntity company,
        EmployeeEntity emp,
        BigDecimal payFactor
    ) {
        BigDecimal annualCtc = emp.getAnnualCtcInr().setScale(2, RoundingMode.HALF_UP);
        BigDecimal fullMonthlyCtc = annualCtc.divide(TWELVE, 6, RoundingMode.HALF_UP);
        BigDecimal effectiveMonthlyCtc = fullMonthlyCtc.multiply(payFactor).setScale(2, RoundingMode.HALF_UP);

        rec.setAnnualCtcInr(annualCtc);
        rec.setMonthlyCtcInr(effectiveMonthlyCtc);

        if (effectiveMonthlyCtc.compareTo(BigDecimal.ZERO) <= 0) {
            rec.setBasicPayInr(BigDecimal.ZERO);
            rec.setHraInr(BigDecimal.ZERO);
            rec.setSpecialAllowanceInr(BigDecimal.ZERO);
            rec.setGrossEarningsInr(BigDecimal.ZERO);
            rec.setPfEmployeeInr(BigDecimal.ZERO);
            rec.setPfEmployerInr(BigDecimal.ZERO);
            rec.setEsiEmployeeInr(BigDecimal.ZERO);
            rec.setEsiEmployerInr(BigDecimal.ZERO);
            rec.setTotalDeductionsInr(BigDecimal.ZERO);
            rec.setNetTakeHomeInr(BigDecimal.ZERO);
            return;
        }

        BigDecimal basicFraction = company.getBasicSalaryPct().divide(HUNDRED, 6, RoundingMode.HALF_UP);
        boolean pfActive = company.isPfEnabled() && emp.isPfApplicable();
        boolean esiCompanyAndEmp = company.isEsiEnabled() && emp.isEsiApplicable();

        BigDecimal pfEmployerOnGrossFactor = pfActive
            ? basicFraction.multiply(company.getPfEmployerRate().divide(HUNDRED, 6, RoundingMode.HALF_UP))
            : BigDecimal.ZERO;

        BigDecimal grossNoEsi = effectiveMonthlyCtc
            .divide(BigDecimal.ONE.add(pfEmployerOnGrossFactor), 2, RoundingMode.HALF_UP);

        boolean esiApplies = esiCompanyAndEmp && grossNoEsi.compareTo(ESI_WAGE_CEILING_INR) <= 0;
        BigDecimal esiEmployerFactor = esiApplies
            ? company.getEsiEmployerRate().divide(HUNDRED, 6, RoundingMode.HALF_UP)
            : BigDecimal.ZERO;

        BigDecimal gross = effectiveMonthlyCtc
            .divide(BigDecimal.ONE.add(pfEmployerOnGrossFactor).add(esiEmployerFactor), 2, RoundingMode.HALF_UP);

        // Re-check statutory ESI wage ceiling after deducting employer ESI share
        if (esiApplies && gross.compareTo(ESI_WAGE_CEILING_INR) > 0) {
            esiApplies = false;
            gross = grossNoEsi;
        }

        BigDecimal basicPay = gross.multiply(basicFraction).setScale(2, RoundingMode.HALF_UP);
        BigDecimal hra = basicPay.multiply(HRA_OF_BASIC_RATE).setScale(2, RoundingMode.HALF_UP);
        BigDecimal specialAllowance = gross.subtract(basicPay).subtract(hra).max(BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);

        BigDecimal pfEmployee = pfActive
            ? basicPay.multiply(company.getPfEmployeeRate()).divide(HUNDRED, 2, RoundingMode.HALF_UP)
            : BigDecimal.ZERO;
        BigDecimal pfEmployer = pfActive
            ? basicPay.multiply(company.getPfEmployerRate()).divide(HUNDRED, 2, RoundingMode.HALF_UP)
            : BigDecimal.ZERO;

        BigDecimal esiEmployee = esiApplies
            ? gross.multiply(company.getEsiEmployeeRate()).divide(HUNDRED, 2, RoundingMode.HALF_UP)
            : BigDecimal.ZERO;
        BigDecimal esiEmployer = esiApplies
            ? gross.multiply(company.getEsiEmployerRate()).divide(HUNDRED, 2, RoundingMode.HALF_UP)
            : BigDecimal.ZERO;

        BigDecimal totalDeductions = pfEmployee.add(esiEmployee).setScale(2, RoundingMode.HALF_UP);
        BigDecimal netTakeHome = gross.subtract(totalDeductions).max(BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);

        rec.setBasicPayInr(basicPay);
        rec.setHraInr(hra);
        rec.setSpecialAllowanceInr(specialAllowance);
        rec.setGrossEarningsInr(gross);
        rec.setPfEmployeeInr(pfEmployee);
        rec.setPfEmployerInr(pfEmployer);
        rec.setEsiEmployeeInr(esiEmployee);
        rec.setEsiEmployerInr(esiEmployer);
        rec.setTotalDeductionsInr(totalDeductions);
        rec.setNetTakeHomeInr(netTakeHome);
    }

    private PayrollMonthSummaryDto buildSummary(
        CompanyEntity company,
        String payMonth,
        List<PayrollRecordEntity> records
    ) {
        UUID companyId = company.getId();
        Map<UUID, EmployeeEntity> empMap = employeeRepository.findByCompanyIdAndStatusAndDeletedAtIsNull(companyId, "ACTIVE")
            .stream().collect(Collectors.toMap(EmployeeEntity::getId, e -> e, (a, b) -> a));
        Map<UUID, String> deptNames = departmentRepository.findByCompanyIdAndDeletedAtIsNullOrderByNameAsc(companyId)
            .stream().collect(Collectors.toMap(DepartmentEntity::getId, DepartmentEntity::getName));

        List<PayrollRecordDto> dtos = new ArrayList<>();
        BigDecimal totalMonthlyCtc = BigDecimal.ZERO;
        BigDecimal totalGross = BigDecimal.ZERO;
        BigDecimal totalPfEmp = BigDecimal.ZERO;
        BigDecimal totalPfEr = BigDecimal.ZERO;
        BigDecimal totalEsiEmp = BigDecimal.ZERO;
        BigDecimal totalEsiEr = BigDecimal.ZERO;
        BigDecimal totalDed = BigDecimal.ZERO;
        BigDecimal totalNet = BigDecimal.ZERO;

        for (PayrollRecordEntity rec : records) {
            EmployeeEntity emp = empMap.get(rec.getEmployeeId());
            if (emp == null) {
                emp = employeeRepository.findByIdAndCompanyIdAndDeletedAtIsNull(rec.getEmployeeId(), companyId).orElse(null);
            }
            dtos.add(toRecordDto(rec, emp, deptNames));
            totalMonthlyCtc = totalMonthlyCtc.add(rec.getMonthlyCtcInr());
            totalGross = totalGross.add(rec.getGrossEarningsInr());
            totalPfEmp = totalPfEmp.add(rec.getPfEmployeeInr());
            totalPfEr = totalPfEr.add(rec.getPfEmployerInr());
            totalEsiEmp = totalEsiEmp.add(rec.getEsiEmployeeInr());
            totalEsiEr = totalEsiEr.add(rec.getEsiEmployerInr());
            totalDed = totalDed.add(rec.getTotalDeductionsInr());
            totalNet = totalNet.add(rec.getNetTakeHomeInr());
        }

        return new PayrollMonthSummaryDto(
            payMonth,
            toConfigDto(company),
            dtos.size(),
            totalMonthlyCtc.setScale(2, RoundingMode.HALF_UP),
            totalGross.setScale(2, RoundingMode.HALF_UP),
            totalPfEmp.setScale(2, RoundingMode.HALF_UP),
            totalPfEr.setScale(2, RoundingMode.HALF_UP),
            totalEsiEmp.setScale(2, RoundingMode.HALF_UP),
            totalEsiEr.setScale(2, RoundingMode.HALF_UP),
            totalDed.setScale(2, RoundingMode.HALF_UP),
            totalNet.setScale(2, RoundingMode.HALF_UP),
            dtos
        );
    }

    private PayrollRecordDto toRecordDto(
        PayrollRecordEntity rec,
        EmployeeEntity emp,
        Map<UUID, String> deptNames
    ) {
        String code = emp != null ? emp.getEmployeeCode() : "-";
        String name = emp != null ? emp.getFullName() : "Former Employee";
        String dept = (emp != null && emp.getDepartmentId() != null)
            ? deptNames.getOrDefault(emp.getDepartmentId(), "-")
            : "-";
        return new PayrollRecordDto(
            rec.getId(),
            rec.getEmployeeId(),
            code,
            name,
            dept,
            rec.getPayMonth(),
            rec.getWorkingDays(),
            rec.getPresentDays(),
            rec.getPaidLeaveDays(),
            rec.getAnnualCtcInr(),
            rec.getMonthlyCtcInr(),
            rec.getBasicPayInr(),
            rec.getHraInr(),
            rec.getSpecialAllowanceInr(),
            rec.getGrossEarningsInr(),
            rec.getPfEmployeeInr(),
            rec.getPfEmployerInr(),
            rec.getEsiEmployeeInr(),
            rec.getEsiEmployerInr(),
            rec.getTotalDeductionsInr(),
            rec.getNetTakeHomeInr(),
            rec.getStatus(),
            rec.getUpdatedAt()
        );
    }

    private PayrollConfigDto toConfigDto(CompanyEntity c) {
        return new PayrollConfigDto(
            c.isPfEnabled(),
            c.isEsiEnabled(),
            c.getPfEmployeeRate(),
            c.getPfEmployerRate(),
            c.getEsiEmployeeRate(),
            c.getEsiEmployerRate(),
            c.getBasicSalaryPct()
        );
    }

    private YearMonth parseYearMonth(String raw) {
        try {
            return YearMonth.parse(raw.trim());
        } catch (DateTimeParseException | NullPointerException ex) {
            throw new BusinessRuleException("INVALID_PAY_MONTH", "payMonth must follow YYYY-MM format (e.g. 2026-12).");
        }
    }

    private int countWorkingDays(LocalDate start, LocalDate end, Set<LocalDate> holidayDates) {
        int count = 0;
        for (LocalDate d = start; !d.isAfter(end); d = d.plusDays(1)) {
            if (d.getDayOfWeek() != DayOfWeek.SUNDAY && !holidayDates.contains(d)) {
                count++;
            }
        }
        return Math.max(1, count);
    }

    private BigDecimal countPaidLeaveDays(
        List<LeaveRequestEntity> leaves,
        LocalDate start,
        LocalDate end,
        Set<LocalDate> holidayDates,
        Set<LocalDate> workedDates
    ) {
        BigDecimal total = BigDecimal.ZERO;
        Set<LocalDate> countedLeaveDates = new HashSet<>();
        for (LeaveRequestEntity lr : leaves) {
            LocalDate from = lr.getStartDate().isBefore(start) ? start : lr.getStartDate();
            LocalDate to = lr.getEndDate().isAfter(end) ? end : lr.getEndDate();
            for (LocalDate d = from; !d.isAfter(to); d = d.plusDays(1)) {
                if (d.getDayOfWeek() == DayOfWeek.SUNDAY || holidayDates.contains(d) || workedDates.contains(d)) {
                    continue;
                }
                if (countedLeaveDates.add(d)) {
                    total = total.add(lr.isHalfDay() ? new BigDecimal("0.50") : BigDecimal.ONE);
                }
            }
        }
        return total;
    }
}
