package com.lexiontech.lexpunch.domain;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "employees")
public class EmployeeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "company_id", nullable = false)
    private UUID companyId;

    @Column(name = "user_id", nullable = false, unique = true)
    private UUID userId;

    @Column(name = "branch_id")
    private UUID branchId;

    @Column(name = "department_id")
    private UUID departmentId;

    @Column(name = "employee_code", nullable = false, length = 50)
    private String employeeCode;

    @Column(name = "first_name", nullable = false, length = 80)
    private String firstName;

    @Column(name = "last_name", nullable = false, length = 80)
    private String lastName;

    @Column(name = "work_email", nullable = false, length = 160)
    private String workEmail;

    @Column(length = 32)
    private String phone;

    @Column(length = 120)
    private String designation;

    @Column(name = "employment_type", nullable = false, length = 40)
    private String employmentType = "FULL_TIME";

    @Column(name = "joining_date", nullable = false)
    private LocalDate joiningDate;

    @Column(name = "reporting_manager_id")
    private UUID reportingManagerId;

    @Column(nullable = false, length = 32)
    private String status = "ACTIVE";

    @Column(name = "face_enrollment_status", nullable = false, length = 32)
    private String faceEnrollmentStatus = "NOT_ENROLLED";

    @Column(name = "face_enrolled_at")
    private Instant faceEnrolledAt;

    @Column(name = "failed_face_attempts", nullable = false)
    private int failedFaceAttempts = 0;

    @Column(name = "face_locked_until")
    private Instant faceLockedUntil;

    @Column(name = "manual_attendance_allowed", nullable = false)
    private boolean manualAttendanceAllowed = true;

    @Column(name = "photo_media_path", length = 500)
    private String photoMediaPath;

    @Column(name = "annual_ctc_inr", nullable = false, precision = 12, scale = 2)
    private BigDecimal annualCtcInr = BigDecimal.ZERO;

    @Column(name = "pf_applicable", nullable = false)
    private boolean pfApplicable = true;

    @Column(name = "esi_applicable", nullable = false)
    private boolean esiApplicable = true;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    @Column(name = "deleted_at")
    private Instant deletedAt;

    @PreUpdate
    void preUpdate() { this.updatedAt = Instant.now(); }

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public UUID getCompanyId() { return companyId; }
    public void setCompanyId(UUID companyId) { this.companyId = companyId; }
    public UUID getUserId() { return userId; }
    public void setUserId(UUID userId) { this.userId = userId; }
    public UUID getBranchId() { return branchId; }
    public void setBranchId(UUID branchId) { this.branchId = branchId; }
    public UUID getDepartmentId() { return departmentId; }
    public void setDepartmentId(UUID departmentId) { this.departmentId = departmentId; }
    public String getEmployeeCode() { return employeeCode; }
    public void setEmployeeCode(String employeeCode) { this.employeeCode = employeeCode; }
    public String getFirstName() { return firstName; }
    public void setFirstName(String firstName) { this.firstName = firstName; }
    public String getLastName() { return lastName; }
    public void setLastName(String lastName) { this.lastName = lastName; }
    public String getWorkEmail() { return workEmail; }
    public void setWorkEmail(String workEmail) { this.workEmail = workEmail; }
    public String getPhone() { return phone; }
    public void setPhone(String phone) { this.phone = phone; }
    public String getDesignation() { return designation; }
    public void setDesignation(String designation) { this.designation = designation; }
    public String getEmploymentType() { return employmentType; }
    public void setEmploymentType(String employmentType) { this.employmentType = employmentType; }
    public LocalDate getJoiningDate() { return joiningDate; }
    public void setJoiningDate(LocalDate joiningDate) { this.joiningDate = joiningDate; }
    public UUID getReportingManagerId() { return reportingManagerId; }
    public void setReportingManagerId(UUID reportingManagerId) { this.reportingManagerId = reportingManagerId; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getFaceEnrollmentStatus() { return faceEnrollmentStatus; }
    public void setFaceEnrollmentStatus(String faceEnrollmentStatus) { this.faceEnrollmentStatus = faceEnrollmentStatus; }
    public Instant getFaceEnrolledAt() { return faceEnrolledAt; }
    public void setFaceEnrolledAt(Instant faceEnrolledAt) { this.faceEnrolledAt = faceEnrolledAt; }
    public int getFailedFaceAttempts() { return failedFaceAttempts; }
    public void setFailedFaceAttempts(int failedFaceAttempts) { this.failedFaceAttempts = failedFaceAttempts; }
    public Instant getFaceLockedUntil() { return faceLockedUntil; }
    public void setFaceLockedUntil(Instant faceLockedUntil) { this.faceLockedUntil = faceLockedUntil; }
    public boolean isManualAttendanceAllowed() { return manualAttendanceAllowed; }
    public void setManualAttendanceAllowed(boolean manualAttendanceAllowed) { this.manualAttendanceAllowed = manualAttendanceAllowed; }
    public String getPhotoMediaPath() { return photoMediaPath; }
    public void setPhotoMediaPath(String photoMediaPath) { this.photoMediaPath = photoMediaPath; }
    public BigDecimal getAnnualCtcInr() { return annualCtcInr != null ? annualCtcInr : BigDecimal.ZERO; }
    public void setAnnualCtcInr(BigDecimal annualCtcInr) { this.annualCtcInr = annualCtcInr != null ? annualCtcInr : BigDecimal.ZERO; }
    public boolean isPfApplicable() { return pfApplicable; }
    public void setPfApplicable(boolean pfApplicable) { this.pfApplicable = pfApplicable; }
    public boolean isEsiApplicable() { return esiApplicable; }
    public void setEsiApplicable(boolean esiApplicable) { this.esiApplicable = esiApplicable; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public Instant getDeletedAt() { return deletedAt; }
    public void setDeletedAt(Instant deletedAt) { this.deletedAt = deletedAt; }

    public String getFullName() {
        return (firstName + " " + lastName).trim();
    }
}
