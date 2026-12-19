package com.lexiontech.lexpunch.domain;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "attendance_corrections")
public class AttendanceCorrectionEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "company_id", nullable = false)
    private UUID companyId;

    @Column(name = "attendance_id", nullable = false)
    private UUID attendanceId;

    @Column(name = "employee_id", nullable = false)
    private UUID employeeId;

    @Column(name = "field_name", nullable = false, length = 80)
    private String fieldName;

    @Column(name = "original_value", columnDefinition = "text")
    private String originalValue;

    @Column(name = "updated_value", nullable = false, columnDefinition = "text")
    private String updatedValue;

    @Column(nullable = false, columnDefinition = "text")
    private String reason;

    @Column(name = "corrected_by", nullable = false)
    private UUID correctedBy;

    @Column(name = "corrected_at", nullable = false)
    private Instant correctedAt = Instant.now();

    public UUID getId() { return id; }
    public UUID getCompanyId() { return companyId; }
    public void setCompanyId(UUID companyId) { this.companyId = companyId; }
    public UUID getAttendanceId() { return attendanceId; }
    public void setAttendanceId(UUID attendanceId) { this.attendanceId = attendanceId; }
    public UUID getEmployeeId() { return employeeId; }
    public void setEmployeeId(UUID employeeId) { this.employeeId = employeeId; }
    public String getFieldName() { return fieldName; }
    public void setFieldName(String fieldName) { this.fieldName = fieldName; }
    public String getOriginalValue() { return originalValue; }
    public void setOriginalValue(String originalValue) { this.originalValue = originalValue; }
    public String getUpdatedValue() { return updatedValue; }
    public void setUpdatedValue(String updatedValue) { this.updatedValue = updatedValue; }
    public String getReason() { return reason; }
    public void setReason(String reason) { this.reason = reason; }
    public UUID getCorrectedBy() { return correctedBy; }
    public void setCorrectedBy(UUID correctedBy) { this.correctedBy = correctedBy; }
    public Instant getCorrectedAt() { return correctedAt; }
}
