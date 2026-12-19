package com.lexiontech.lexpunch.domain;

import jakarta.persistence.*;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.UUID;

@Entity
@Table(name = "shifts")
public class ShiftEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "company_id", nullable = false)
    private UUID companyId;

    @Column(name = "branch_id")
    private UUID branchId;

    @Column(nullable = false, length = 120)
    private String name;

    @Column(name = "shift_type", nullable = false, length = 32)
    private String shiftType;

    @Column(name = "start_time", nullable = false)
    private LocalTime startTime;

    @Column(name = "end_time", nullable = false)
    private LocalTime endTime;

    @Column(name = "is_overnight", nullable = false)
    private boolean overnight = false;

    @Column(name = "grace_period_minutes", nullable = false)
    private int gracePeriodMinutes = 15;

    @Column(name = "half_day_threshold_minutes", nullable = false)
    private int halfDayThresholdMinutes = 240;

    @Column(name = "full_day_threshold_minutes", nullable = false)
    private int fullDayThresholdMinutes = 480;

    @Column(name = "break_duration_minutes", nullable = false)
    private int breakDurationMinutes = 60;

    @Column(name = "overtime_enabled", nullable = false)
    private boolean overtimeEnabled = true;

    @Column(name = "overtime_threshold_minutes", nullable = false)
    private int overtimeThresholdMinutes = 30;

    @Column(name = "weekly_off_days", nullable = false, length = 64)
    private String weeklyOffDays = "SUNDAY";

    @Column(name = "effective_from")
    private LocalDate effectiveFrom;

    @Column(name = "effective_to")
    private LocalDate effectiveTo;

    @Column(name = "is_active", nullable = false)
    private boolean active = true;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    @Column(name = "deleted_at")
    private Instant deletedAt;

    @PreUpdate
    void preUpdate() { this.updatedAt = Instant.now(); }

    public UUID getId() { return id; }
    public UUID getCompanyId() { return companyId; }
    public void setCompanyId(UUID companyId) { this.companyId = companyId; }
    public UUID getBranchId() { return branchId; }
    public void setBranchId(UUID branchId) { this.branchId = branchId; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getShiftType() { return shiftType; }
    public void setShiftType(String shiftType) { this.shiftType = shiftType; }
    public LocalTime getStartTime() { return startTime; }
    public void setStartTime(LocalTime startTime) { this.startTime = startTime; }
    public LocalTime getEndTime() { return endTime; }
    public void setEndTime(LocalTime endTime) { this.endTime = endTime; }
    public boolean isOvernight() { return overnight; }
    public void setOvernight(boolean overnight) { this.overnight = overnight; }
    public int getGracePeriodMinutes() { return gracePeriodMinutes; }
    public void setGracePeriodMinutes(int gracePeriodMinutes) { this.gracePeriodMinutes = gracePeriodMinutes; }
    public int getHalfDayThresholdMinutes() { return halfDayThresholdMinutes; }
    public void setHalfDayThresholdMinutes(int halfDayThresholdMinutes) { this.halfDayThresholdMinutes = halfDayThresholdMinutes; }
    public int getFullDayThresholdMinutes() { return fullDayThresholdMinutes; }
    public void setFullDayThresholdMinutes(int fullDayThresholdMinutes) { this.fullDayThresholdMinutes = fullDayThresholdMinutes; }
    public int getBreakDurationMinutes() { return breakDurationMinutes; }
    public void setBreakDurationMinutes(int breakDurationMinutes) { this.breakDurationMinutes = breakDurationMinutes; }
    public boolean isOvertimeEnabled() { return overtimeEnabled; }
    public void setOvertimeEnabled(boolean overtimeEnabled) { this.overtimeEnabled = overtimeEnabled; }
    public int getOvertimeThresholdMinutes() { return overtimeThresholdMinutes; }
    public void setOvertimeThresholdMinutes(int overtimeThresholdMinutes) { this.overtimeThresholdMinutes = overtimeThresholdMinutes; }
    public String getWeeklyOffDays() { return weeklyOffDays; }
    public void setWeeklyOffDays(String weeklyOffDays) { this.weeklyOffDays = weeklyOffDays; }
    public LocalDate getEffectiveFrom() { return effectiveFrom; }
    public void setEffectiveFrom(LocalDate effectiveFrom) { this.effectiveFrom = effectiveFrom; }
    public LocalDate getEffectiveTo() { return effectiveTo; }
    public void setEffectiveTo(LocalDate effectiveTo) { this.effectiveTo = effectiveTo; }
    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public Instant getDeletedAt() { return deletedAt; }
    public void setDeletedAt(Instant deletedAt) { this.deletedAt = deletedAt; }
}
