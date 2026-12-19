package com.lexiontech.lexpunch.domain;

import jakarta.persistence.*;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "attendance")
public class AttendanceEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "company_id", nullable = false)
    private UUID companyId;

    @Column(name = "employee_id", nullable = false)
    private UUID employeeId;

    @Column(name = "branch_id")
    private UUID branchId;

    @Column(name = "shift_id")
    private UUID shiftId;

    @Column(name = "attendance_date", nullable = false)
    private LocalDate attendanceDate;

    @Column(nullable = false, length = 32)
    private String status;

    @Column(name = "first_check_in_at")
    private Instant firstCheckInAt;

    @Column(name = "last_check_out_at")
    private Instant lastCheckOutAt;

    @Column(name = "total_work_minutes", nullable = false)
    private int totalWorkMinutes = 0;

    @Column(name = "total_break_minutes", nullable = false)
    private int totalBreakMinutes = 0;

    @Column(name = "late_minutes", nullable = false)
    private int lateMinutes = 0;

    @Column(name = "early_departure_minutes", nullable = false)
    private int earlyDepartureMinutes = 0;

    @Column(name = "overtime_minutes", nullable = false)
    private int overtimeMinutes = 0;

    @Column(name = "current_punch_state", nullable = false, length = 32)
    private String currentPunchState = "NOT_CHECKED_IN";

    @Column(name = "is_manual_corrected", nullable = false)
    private boolean manualCorrected = false;

    @Column(name = "last_corrected_by")
    private UUID lastCorrectedBy;

    @Column(name = "last_corrected_at")
    private Instant lastCorrectedAt;

    @Column(name = "correction_reason", columnDefinition = "text")
    private String correctionReason;

    @Column(columnDefinition = "text")
    private String notes;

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
    public UUID getBranchId() { return branchId; }
    public void setBranchId(UUID branchId) { this.branchId = branchId; }
    public UUID getShiftId() { return shiftId; }
    public void setShiftId(UUID shiftId) { this.shiftId = shiftId; }
    public LocalDate getAttendanceDate() { return attendanceDate; }
    public void setAttendanceDate(LocalDate attendanceDate) { this.attendanceDate = attendanceDate; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public Instant getFirstCheckInAt() { return firstCheckInAt; }
    public void setFirstCheckInAt(Instant firstCheckInAt) { this.firstCheckInAt = firstCheckInAt; }
    public Instant getLastCheckOutAt() { return lastCheckOutAt; }
    public void setLastCheckOutAt(Instant lastCheckOutAt) { this.lastCheckOutAt = lastCheckOutAt; }
    public int getTotalWorkMinutes() { return totalWorkMinutes; }
    public void setTotalWorkMinutes(int totalWorkMinutes) { this.totalWorkMinutes = totalWorkMinutes; }
    public int getTotalBreakMinutes() { return totalBreakMinutes; }
    public void setTotalBreakMinutes(int totalBreakMinutes) { this.totalBreakMinutes = totalBreakMinutes; }
    public int getLateMinutes() { return lateMinutes; }
    public void setLateMinutes(int lateMinutes) { this.lateMinutes = lateMinutes; }
    public int getEarlyDepartureMinutes() { return earlyDepartureMinutes; }
    public void setEarlyDepartureMinutes(int earlyDepartureMinutes) { this.earlyDepartureMinutes = earlyDepartureMinutes; }
    public int getOvertimeMinutes() { return overtimeMinutes; }
    public void setOvertimeMinutes(int overtimeMinutes) { this.overtimeMinutes = overtimeMinutes; }
    public String getCurrentPunchState() { return currentPunchState; }
    public void setCurrentPunchState(String currentPunchState) { this.currentPunchState = currentPunchState; }
    public boolean isManualCorrected() { return manualCorrected; }
    public void setManualCorrected(boolean manualCorrected) { this.manualCorrected = manualCorrected; }
    public UUID getLastCorrectedBy() { return lastCorrectedBy; }
    public void setLastCorrectedBy(UUID lastCorrectedBy) { this.lastCorrectedBy = lastCorrectedBy; }
    public Instant getLastCorrectedAt() { return lastCorrectedAt; }
    public void setLastCorrectedAt(Instant lastCorrectedAt) { this.lastCorrectedAt = lastCorrectedAt; }
    public String getCorrectionReason() { return correctionReason; }
    public void setCorrectionReason(String correctionReason) { this.correctionReason = correctionReason; }
    public String getNotes() { return notes; }
    public void setNotes(String notes) { this.notes = notes; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
