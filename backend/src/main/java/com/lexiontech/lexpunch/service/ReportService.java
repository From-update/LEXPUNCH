package com.lexiontech.lexpunch.service;

import com.lexiontech.lexpunch.domain.*;
import com.lexiontech.lexpunch.dto.AttendanceDtos.AttendanceSummaryDto;
import com.lexiontech.lexpunch.dto.ReportDtos.*;
import com.lexiontech.lexpunch.repository.*;
import com.lexiontech.lexpunch.security.TenantGuard;
import com.lowagie.text.Document;
import com.lowagie.text.FontFactory;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class ReportService {

    private final EmployeeRepository employeeRepository;
    private final AttendanceRepository attendanceRepository;
    private final LeaveRequestRepository leaveRequestRepository;
    private final DepartmentRepository departmentRepository;
    private final BranchRepository branchRepository;
    private final CompanyRepository companyRepository;
    private final AttendanceService attendanceService;
    private final TenantGuard tenantGuard;

    public ReportService(
        EmployeeRepository employeeRepository,
        AttendanceRepository attendanceRepository,
        LeaveRequestRepository leaveRequestRepository,
        DepartmentRepository departmentRepository,
        BranchRepository branchRepository,
        CompanyRepository companyRepository,
        AttendanceService attendanceService,
        TenantGuard tenantGuard
    ) {
        this.employeeRepository = employeeRepository;
        this.attendanceRepository = attendanceRepository;
        this.leaveRequestRepository = leaveRequestRepository;
        this.departmentRepository = departmentRepository;
        this.branchRepository = branchRepository;
        this.companyRepository = companyRepository;
        this.attendanceService = attendanceService;
        this.tenantGuard = tenantGuard;
    }

    @Transactional(readOnly = true)
    public DashboardOverviewDto getOverview(LocalDate targetDate) {
        UUID companyId = tenantGuard.requireCompanyId();
        CompanyEntity company = companyRepository.findByIdAndDeletedAtIsNull(companyId).orElse(null);
        ZoneId zone = AttendanceService.safeZone(company != null ? company.getTimezone() : "Asia/Kolkata");
        LocalDate date = targetDate != null ? targetDate : LocalDate.now(zone);

        List<EmployeeEntity> activeEmployees = employeeRepository.findByCompanyIdAndStatusAndDeletedAtIsNull(companyId, "ACTIVE");
        long totalEmployees = activeEmployees.size();

        List<AttendanceEntity> dayAttendance = attendanceRepository.findByCompanyIdAndAttendanceDate(companyId, date);
        Map<UUID, AttendanceEntity> byEmp = dayAttendance.stream()
            .collect(Collectors.toMap(AttendanceEntity::getEmployeeId, a -> a, (a, b) -> a));

        Set<UUID> onLeaveIds = leaveRequestRepository.findCompanyApprovedLeavesOnDate(companyId, date)
            .stream().map(LeaveRequestEntity::getEmployeeId).collect(Collectors.toSet());

        long present = dayAttendance.stream().filter(a -> List.of("PRESENT", "LATE", "HALF_DAY").contains(a.getStatus())).count();
        long late = dayAttendance.stream().filter(a -> "LATE".equals(a.getStatus()) || a.getLateMinutes() > 0).count();
        long currentlyWorking = dayAttendance.stream().filter(a -> List.of("CHECKED_IN", "ON_BREAK").contains(a.getCurrentPunchState())).count();
        long onLeave = onLeaveIds.size();
        long absent = Math.max(0, totalEmployees - present - onLeave);
        double pct = totalEmployees > 0 ? Math.round((present * 1000.0) / totalEmployees) / 10.0 : 0.0;

        // 7-day trend
        LocalDate start = date.minusDays(6);
        List<AttendanceEntity> weekRows = attendanceRepository.findByCompanyIdAndAttendanceDateBetween(companyId, start, date);
        Map<LocalDate, List<AttendanceEntity>> byDate = weekRows.stream().collect(Collectors.groupingBy(AttendanceEntity::getAttendanceDate));
        List<TrendPointDto> trend = new ArrayList<>();
        for (int i = 0; i < 7; i++) {
            LocalDate d = start.plusDays(i);
            List<AttendanceEntity> rows = byDate.getOrDefault(d, List.of());
            long dPres = rows.stream().filter(a -> List.of("PRESENT", "LATE", "HALF_DAY").contains(a.getStatus())).count();
            long dLate = rows.stream().filter(a -> "LATE".equals(a.getStatus()) || a.getLateMinutes() > 0).count();
            long dLeave = leaveRequestRepository.findCompanyApprovedLeavesOnDate(companyId, d).size();
            long dAbs = Math.max(0, totalEmployees - dPres - dLeave);
            trend.add(new TrendPointDto(d, dPres, dLate, dAbs, dLeave));
        }

        // Department breakdown
        Map<UUID, String> deptNames = departmentRepository.findByCompanyIdAndDeletedAtIsNullOrderByNameAsc(companyId)
            .stream().collect(Collectors.toMap(DepartmentEntity::getId, DepartmentEntity::getName));
        Map<String, List<EmployeeEntity>> empsByDept = activeEmployees.stream()
            .collect(Collectors.groupingBy(e -> e.getDepartmentId() != null ? deptNames.getOrDefault(e.getDepartmentId(), "Unassigned") : "Unassigned"));

        List<DepartmentStatDto> deptStats = empsByDept.entrySet().stream().map(entry -> {
            long tot = entry.getValue().size();
            long p = entry.getValue().stream().filter(e -> {
                AttendanceEntity a = byEmp.get(e.getId());
                return a != null && List.of("PRESENT", "LATE", "HALF_DAY").contains(a.getStatus());
            }).count();
            long l = entry.getValue().stream().filter(e -> {
                AttendanceEntity a = byEmp.get(e.getId());
                return a != null && ("LATE".equals(a.getStatus()) || a.getLateMinutes() > 0);
            }).count();
            double rate = tot > 0 ? Math.round((p * 1000.0) / tot) / 10.0 : 0.0;
            return new DepartmentStatDto(entry.getKey(), tot, p, l, rate);
        }).toList();

        // Branch breakdown
        Map<UUID, String> branchNames = branchRepository.findByCompanyIdAndDeletedAtIsNullOrderByNameAsc(companyId)
            .stream().collect(Collectors.toMap(BranchEntity::getId, BranchEntity::getName));
        Map<String, List<EmployeeEntity>> empsByBranch = activeEmployees.stream()
            .collect(Collectors.groupingBy(e -> e.getBranchId() != null ? branchNames.getOrDefault(e.getBranchId(), "Unassigned") : "Unassigned"));

        List<BranchStatDto> branchStats = empsByBranch.entrySet().stream().map(entry -> {
            long tot = entry.getValue().size();
            long p = entry.getValue().stream().filter(e -> {
                AttendanceEntity a = byEmp.get(e.getId());
                return a != null && List.of("PRESENT", "LATE", "HALF_DAY").contains(a.getStatus());
            }).count();
            long l = entry.getValue().stream().filter(e -> {
                AttendanceEntity a = byEmp.get(e.getId());
                return a != null && ("LATE".equals(a.getStatus()) || a.getLateMinutes() > 0);
            }).count();
            double rate = tot > 0 ? Math.round((p * 1000.0) / tot) / 10.0 : 0.0;
            return new BranchStatDto(entry.getKey(), tot, p, l, rate);
        }).toList();

        return new DashboardOverviewDto(
            totalEmployees, present, absent, late, onLeave, currentlyWorking, pct,
            trend, deptStats, branchStats
        );
    }

    @Transactional(readOnly = true)
    public List<AttendanceSummaryDto> getDailyReport(LocalDate date) {
        UUID companyId = tenantGuard.requireCompanyId();
        LocalDate effective = date != null ? date : LocalDate.now();
        return attendanceRepository.findByCompanyIdAndAttendanceDate(companyId, effective)
            .stream().map(attendanceService::toSummaryDto).toList();
    }

    @Transactional(readOnly = true)
    public List<MonthlyEmployeeReportRow> getMonthlyReport(int year, int month) {
        UUID companyId = tenantGuard.requireCompanyId();
        YearMonth ym = YearMonth.of(year, month);
        LocalDate start = ym.atDay(1);
        LocalDate end = ym.atEndOfMonth();

        List<EmployeeEntity> employees = employeeRepository.findByCompanyIdAndStatusAndDeletedAtIsNull(companyId, "ACTIVE");
        List<AttendanceEntity> rows = attendanceRepository.findByCompanyIdAndAttendanceDateBetween(companyId, start, end);
        Map<UUID, List<AttendanceEntity>> byEmp = rows.stream().collect(Collectors.groupingBy(AttendanceEntity::getEmployeeId));

        Map<UUID, String> deptNames = departmentRepository.findByCompanyIdAndDeletedAtIsNullOrderByNameAsc(companyId)
            .stream().collect(Collectors.toMap(DepartmentEntity::getId, DepartmentEntity::getName));
        Map<UUID, String> branchNames = branchRepository.findByCompanyIdAndDeletedAtIsNullOrderByNameAsc(companyId)
            .stream().collect(Collectors.toMap(BranchEntity::getId, BranchEntity::getName));

        List<MonthlyEmployeeReportRow> result = new ArrayList<>();
        for (EmployeeEntity emp : employees) {
            List<AttendanceEntity> empRows = byEmp.getOrDefault(emp.getId(), List.of());
            long present = empRows.stream().filter(a -> List.of("PRESENT", "LATE").contains(a.getStatus())).count();
            long late = empRows.stream().filter(a -> "LATE".equals(a.getStatus()) || a.getLateMinutes() > 0).count();
            long half = empRows.stream().filter(a -> "HALF_DAY".equals(a.getStatus())).count();
            long abs = empRows.stream().filter(a -> "ABSENT".equals(a.getStatus())).count();
            long leaves = empRows.stream().filter(a -> "ON_LEAVE".equals(a.getStatus())).count();
            long workMin = empRows.stream().mapToLong(AttendanceEntity::getTotalWorkMinutes).sum();
            long otMin = empRows.stream().mapToLong(AttendanceEntity::getOvertimeMinutes).sum();

            result.add(new MonthlyEmployeeReportRow(
                emp.getEmployeeCode(),
                emp.getFullName(),
                emp.getDepartmentId() != null ? deptNames.getOrDefault(emp.getDepartmentId(), "-") : "-",
                emp.getBranchId() != null ? branchNames.getOrDefault(emp.getBranchId(), "-") : "-",
                present, late, half, abs, leaves, workMin, otMin
            ));
        }
        return result;
    }

    @Transactional(readOnly = true)
    public byte[] exportAttendanceExcel(LocalDate fromDate, LocalDate toDate) {
        UUID companyId = tenantGuard.requireCompanyId();
        LocalDate start = fromDate != null ? fromDate : LocalDate.now().minusDays(30);
        LocalDate end = toDate != null ? toDate : LocalDate.now();
        List<AttendanceSummaryDto> rows = attendanceRepository.findByCompanyIdAndAttendanceDateBetween(companyId, start, end)
            .stream().map(attendanceService::toSummaryDto).toList();

        try (Workbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = wb.createSheet("LexPunch Attendance");
            Row header = sheet.createRow(0);
            String[] cols = {"Date", "Emp Code", "Employee", "Branch", "Department", "Status", "Check-In (UTC)", "Check-Out (UTC)", "Work Mins", "Break Mins", "Late Mins", "Overtime Mins"};
            for (int i = 0; i < cols.length; i++) {
                header.createCell(i).setCellValue(cols[i]);
            }
            int rIdx = 1;
            for (AttendanceSummaryDto r : rows) {
                Row row = sheet.createRow(rIdx++);
                row.createCell(0).setCellValue(r.attendanceDate().toString());
                row.createCell(1).setCellValue(r.employeeCode() != null ? r.employeeCode() : "");
                row.createCell(2).setCellValue(r.employeeName());
                row.createCell(3).setCellValue(r.branchName() != null ? r.branchName() : "-");
                row.createCell(4).setCellValue(r.departmentName() != null ? r.departmentName() : "-");
                row.createCell(5).setCellValue(r.status());
                row.createCell(6).setCellValue(r.firstCheckInAt() != null ? r.firstCheckInAt().toString() : "-");
                row.createCell(7).setCellValue(r.lastCheckOutAt() != null ? r.lastCheckOutAt().toString() : "-");
                row.createCell(8).setCellValue(r.totalWorkMinutes());
                row.createCell(9).setCellValue(r.totalBreakMinutes());
                row.createCell(10).setCellValue(r.lateMinutes());
                row.createCell(11).setCellValue(r.overtimeMinutes());
            }
            wb.write(out);
            return out.toByteArray();
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to generate Excel export", ex);
        }
    }

    @Transactional(readOnly = true)
    public byte[] exportAttendancePdf(LocalDate fromDate, LocalDate toDate) {
        UUID companyId = tenantGuard.requireCompanyId();
        LocalDate start = fromDate != null ? fromDate : LocalDate.now().minusDays(30);
        LocalDate end = toDate != null ? toDate : LocalDate.now();
        CompanyEntity company = companyRepository.findByIdAndDeletedAtIsNull(companyId).orElse(null);
        List<AttendanceSummaryDto> rows = attendanceRepository.findByCompanyIdAndAttendanceDateBetween(companyId, start, end)
            .stream().map(attendanceService::toSummaryDto).toList();

        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Document doc = new Document(PageSize.A4.rotate());
            PdfWriter.getInstance(doc, out);
            doc.open();

            var titleFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 16, new Color(101, 26, 138));
            var subFont = FontFactory.getFont(FontFactory.HELVETICA, 10, Color.DARK_GRAY);
            doc.add(new Paragraph("LexPunch Attendance Report — " + (company != null ? company.getName() : "Company"), titleFont));
            doc.add(new Paragraph("Range: " + start + " to " + end + " | Smart Attendance. Verified Presence.", subFont));
            doc.add(new Paragraph(" "));

            PdfPTable table = new PdfPTable(8);
            table.setWidthPercentage(100);
            String[] headers = {"Date", "Code", "Employee", "Branch", "Status", "Work Mins", "Late Mins", "Overtime"};
            for (String h : headers) {
                PdfPCell cell = new PdfPCell(new Phrase(h, FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9, Color.WHITE)));
                cell.setBackgroundColor(new Color(171, 44, 179));
                cell.setPadding(5);
                table.addCell(cell);
            }
            for (AttendanceSummaryDto r : rows) {
                table.addCell(r.attendanceDate().toString());
                table.addCell(r.employeeCode() != null ? r.employeeCode() : "-");
                table.addCell(r.employeeName());
                table.addCell(r.branchName() != null ? r.branchName() : "-");
                table.addCell(r.status());
                table.addCell(String.valueOf(r.totalWorkMinutes()));
                table.addCell(String.valueOf(r.lateMinutes()));
                table.addCell(String.valueOf(r.overtimeMinutes()));
            }
            doc.add(table);
            doc.close();
            return out.toByteArray();
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to generate PDF export", ex);
        }
    }
}
