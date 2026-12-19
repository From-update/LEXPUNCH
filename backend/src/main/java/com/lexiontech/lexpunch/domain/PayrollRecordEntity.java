package com.lexiontech.lexpunch.domain;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "payroll_records")
public class PayrollRecordEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "company_id", nullable = false)
    private UUID companyId;

    @Column(name = "employee_id", nullable = false)
    private UUID employeeId;

    @Column(name = "pay_month", nullable = false, length = 7)
    private String payMonth;

    @Column(name = "working_days", nullable = false)
    private int workingDays;

    @Column(name = "present_days", nullable = false, precision = 5, scale = 2)
    private BigDecimal presentDays = BigDecimal.ZERO;

    @Column(name = "paid_leave_days", nullable = false, precision = 5, scale = 2)
    private BigDecimal paidLeaveDays = BigDecimal.ZERO;

    @Column(name = "annual_ctc_inr", nullable = false, precision = 12, scale = 2)
    private BigDecimal annualCtcInr = BigDecimal.ZERO;

    @Column(name = "monthly_ctc_inr", nullable = false, precision = 12, scale = 2)
    private BigDecimal monthlyCtcInr = BigDecimal.ZERO;

    @Column(name = "basic_pay_inr", nullable = false, precision = 12, scale = 2)
    private BigDecimal basicPayInr = BigDecimal.ZERO;

    @Column(name = "hra_inr", nullable = false, precision = 12, scale = 2)
    private BigDecimal hraInr = BigDecimal.ZERO;

    @Column(name = "special_allowance_inr", nullable = false, precision = 12, scale = 2)
    private BigDecimal specialAllowanceInr = BigDecimal.ZERO;

    @Column(name = "gross_earnings_inr", nullable = false, precision = 12, scale = 2)
    private BigDecimal grossEarningsInr = BigDecimal.ZERO;

    @Column(name = "pf_employee_inr", nullable = false, precision = 12, scale = 2)
    private BigDecimal pfEmployeeInr = BigDecimal.ZERO;

    @Column(name = "pf_employer_inr", nullable = false, precision = 12, scale = 2)
    private BigDecimal pfEmployerInr = BigDecimal.ZERO;

    @Column(name = "esi_employee_inr", nullable = false, precision = 12, scale = 2)
    private BigDecimal esiEmployeeInr = BigDecimal.ZERO;

    @Column(name = "esi_employer_inr", nullable = false, precision = 12, scale = 2)
    private BigDecimal esiEmployerInr = BigDecimal.ZERO;

    @Column(name = "total_deductions_inr", nullable = false, precision = 12, scale = 2)
    private BigDecimal totalDeductionsInr = BigDecimal.ZERO;

    @Column(name = "net_take_home_inr", nullable = false, precision = 12, scale = 2)
    private BigDecimal netTakeHomeInr = BigDecimal.ZERO;

    @Column(nullable = false, length = 24)
    private String status = "DRAFT";

    @Column(name = "generated_by")
    private UUID generatedBy;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    @PreUpdate
    void preUpdate() { this.updatedAt = Instant.now(); }

    public UUID getId() { return id; }
    public UUID getCompanyId() { return companyId; }
    public void setCompanyId(UUID companyId) { this.companyId = companyId; }
    public UUID getEmployeeId() { return employeeId; }
    public void setEmployeeId(UUID employeeId) { this.employeeId = employeeId; }
    public String getPayMonth() { return payMonth; }
    public void setPayMonth(String payMonth) { this.payMonth = payMonth; }
    public int getWorkingDays() { return workingDays; }
    public void setWorkingDays(int workingDays) { this.workingDays = workingDays; }
    public BigDecimal getPresentDays() { return presentDays; }
    public void setPresentDays(BigDecimal presentDays) { this.presentDays = presentDays; }
    public BigDecimal getPaidLeaveDays() { return paidLeaveDays; }
    public void setPaidLeaveDays(BigDecimal paidLeaveDays) { this.paidLeaveDays = paidLeaveDays; }
    public BigDecimal getAnnualCtcInr() { return annualCtcInr; }
    public void setAnnualCtcInr(BigDecimal annualCtcInr) { this.annualCtcInr = annualCtcInr; }
    public BigDecimal getMonthlyCtcInr() { return monthlyCtcInr; }
    public void setMonthlyCtcInr(BigDecimal monthlyCtcInr) { this.monthlyCtcInr = monthlyCtcInr; }
    public BigDecimal getBasicPayInr() { return basicPayInr; }
    public void setBasicPayInr(BigDecimal basicPayInr) { this.basicPayInr = basicPayInr; }
    public BigDecimal getHraInr() { return hraInr; }
    public void setHraInr(BigDecimal hraInr) { this.hraInr = hraInr; }
    public BigDecimal getSpecialAllowanceInr() { return specialAllowanceInr; }
    public void setSpecialAllowanceInr(BigDecimal specialAllowanceInr) { this.specialAllowanceInr = specialAllowanceInr; }
    public BigDecimal getGrossEarningsInr() { return grossEarningsInr; }
    public void setGrossEarningsInr(BigDecimal grossEarningsInr) { this.grossEarningsInr = grossEarningsInr; }
    public BigDecimal getPfEmployeeInr() { return pfEmployeeInr; }
    public void setPfEmployeeInr(BigDecimal pfEmployeeInr) { this.pfEmployeeInr = pfEmployeeInr; }
    public BigDecimal getPfEmployerInr() { return pfEmployerInr; }
    public void setPfEmployerInr(BigDecimal pfEmployerInr) { this.pfEmployerInr = pfEmployerInr; }
    public BigDecimal getEsiEmployeeInr() { return esiEmployeeInr; }
    public void setEsiEmployeeInr(BigDecimal esiEmployeeInr) { this.esiEmployeeInr = esiEmployeeInr; }
    public BigDecimal getEsiEmployerInr() { return esiEmployerInr; }
    public void setEsiEmployerInr(BigDecimal esiEmployerInr) { this.esiEmployerInr = esiEmployerInr; }
    public BigDecimal getTotalDeductionsInr() { return totalDeductionsInr; }
    public void setTotalDeductionsInr(BigDecimal totalDeductionsInr) { this.totalDeductionsInr = totalDeductionsInr; }
    public BigDecimal getNetTakeHomeInr() { return netTakeHomeInr; }
    public void setNetTakeHomeInr(BigDecimal netTakeHomeInr) { this.netTakeHomeInr = netTakeHomeInr; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public UUID getGeneratedBy() { return generatedBy; }
    public void setGeneratedBy(UUID generatedBy) { this.generatedBy = generatedBy; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
