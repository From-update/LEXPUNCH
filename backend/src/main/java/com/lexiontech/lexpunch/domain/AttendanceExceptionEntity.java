package com.lexiontech.lexpunch.domain;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

@Entity
@Table(name = "attendance_exceptions")
public class AttendanceExceptionEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "company_id", nullable = false)
    private UUID companyId;

    @Column(name = "employee_id", nullable = false)
    private UUID employeeId;

    @Column(name = "attendance_id")
    private UUID attendanceId;

    @Column(name = "punch_id")
    private UUID punchId;

    @Column(name = "exception_type", nullable = false, length = 48)
    private String exceptionType;

    @Column(name = "requested_punch_type", length = 32)
    private String requestedPunchType;

    @Column(name = "requested_timestamp")
    private Instant requestedTimestamp;

    @Column(nullable = false, columnDefinition = "text")
    private String reason;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "evidence_metadata", columnDefinition = "jsonb")
    private Map<String, Object> evidenceMetadata;

    @Column(nullable = false, length = 32)
    private String status = "PENDING";

    @Column(name = "reviewed_by")
    private UUID reviewedBy;

    @Column(name = "reviewed_at")
    private Instant reviewedAt;

    @Column(name = "reviewer_remarks", columnDefinition = "text")
    private String reviewerRemarks;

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
    public UUID getAttendanceId() { return attendanceId; }
    public void setAttendanceId(UUID attendanceId) { this.attendanceId = attendanceId; }
    public UUID getPunchId() { return punchId; }
    public void setPunchId(UUID punchId) { this.punchId = punchId; }
    public String getExceptionType() { return exceptionType; }
    public void setExceptionType(String exceptionType) { this.exceptionType = exceptionType; }
    public String getRequestedPunchType() { return requestedPunchType; }
    public void setRequestedPunchType(String requestedPunchType) { this.requestedPunchType = requestedPunchType; }
    public Instant getRequestedTimestamp() { return requestedTimestamp; }
    public void setRequestedTimestamp(Instant requestedTimestamp) { this.requestedTimestamp = requestedTimestamp; }
    public String getReason() { return reason; }
    public void setReason(String reason) { this.reason = reason; }
    public Map<String, Object> getEvidenceMetadata() { return evidenceMetadata; }
    public void setEvidenceMetadata(Map<String, Object> evidenceMetadata) { this.evidenceMetadata = evidenceMetadata; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public UUID getReviewedBy() { return reviewedBy; }
    public void setReviewedBy(UUID reviewedBy) { this.reviewedBy = reviewedBy; }
    public Instant getReviewedAt() { return reviewedAt; }
    public void setReviewedAt(Instant reviewedAt) { this.reviewedAt = reviewedAt; }
    public String getReviewerRemarks() { return reviewerRemarks; }
    public void setReviewerRemarks(String reviewerRemarks) { this.reviewerRemarks = reviewerRemarks; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
