package com.lexiontech.lexpunch.domain;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "companies")
public class CompanyEntity {

    public static final List<String> ALL_TENANT_PAGES = List.of(
        "overview",
        "branches",
        "departments",
        "employees",
        "attendance",
        "shifts",
        "leaves",
        "payroll",
        "geofences",
        "reports",
        "subscriptions",
        "notifications",
        "settings",
        "audit_logs"
    );

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false, length = 160)
    private String name;

    @Column(nullable = false, unique = true, length = 100)
    private String slug;

    @Column(name = "legal_name", length = 200)
    private String legalName;

    @Column(length = 100)
    private String industry;

    @Column(nullable = false, length = 160)
    private String email;

    @Column(length = 32)
    private String phone;

    @Column(length = 255)
    private String website;

    @Column(columnDefinition = "text")
    private String address;

    @Column(nullable = false, length = 64)
    private String timezone = "Asia/Kolkata";

    @Column(nullable = false, length = 10)
    private String currency = "INR";

    @Column(nullable = false, length = 32)
    private String status = "ACTIVE";

    @Column(name = "geofence_enabled", nullable = false)
    private boolean geofenceEnabled = true;

    @Column(name = "allow_geofence_exception", nullable = false)
    private boolean allowGeofenceException = true;

    @Column(name = "require_face_liveness", nullable = false)
    private boolean requireFaceLiveness = true;

    @Column(name = "face_match_threshold", nullable = false, precision = 4, scale = 3)
    private BigDecimal faceMatchThreshold = new BigDecimal("0.650");

    @Column(name = "face_detection_threshold", nullable = false, precision = 4, scale = 3)
    private BigDecimal faceDetectionThreshold = new BigDecimal("0.850");

    @Column(name = "biometric_retention_days", nullable = false)
    private int biometricRetentionDays = 90;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "enabled_pages", nullable = false, columnDefinition = "jsonb")
    private List<String> enabledPages = new ArrayList<>(ALL_TENANT_PAGES);

    @Column(name = "pf_enabled", nullable = false)
    private boolean pfEnabled = true;

    @Column(name = "esi_enabled", nullable = false)
    private boolean esiEnabled = true;

    @Column(name = "pf_employee_rate", nullable = false, precision = 5, scale = 2)
    private BigDecimal pfEmployeeRate = new BigDecimal("12.00");

    @Column(name = "pf_employer_rate", nullable = false, precision = 5, scale = 2)
    private BigDecimal pfEmployerRate = new BigDecimal("12.00");

    @Column(name = "esi_employee_rate", nullable = false, precision = 5, scale = 2)
    private BigDecimal esiEmployeeRate = new BigDecimal("0.75");

    @Column(name = "esi_employer_rate", nullable = false, precision = 5, scale = 2)
    private BigDecimal esiEmployerRate = new BigDecimal("3.25");

    @Column(name = "basic_salary_pct", nullable = false, precision = 5, scale = 2)
    private BigDecimal basicSalaryPct = new BigDecimal("50.00");

    @Column(name = "max_employees_override")
    private Integer maxEmployeesOverride;

    @Column(name = "logo_url", length = 500)
    private String logoUrl;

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
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getSlug() { return slug; }
    public void setSlug(String slug) { this.slug = slug; }
    public String getLegalName() { return legalName; }
    public void setLegalName(String legalName) { this.legalName = legalName; }
    public String getIndustry() { return industry; }
    public void setIndustry(String industry) { this.industry = industry; }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    public String getPhone() { return phone; }
    public void setPhone(String phone) { this.phone = phone; }
    public String getWebsite() { return website; }
    public void setWebsite(String website) { this.website = website; }
    public String getAddress() { return address; }
    public void setAddress(String address) { this.address = address; }
    public String getTimezone() { return timezone; }
    public void setTimezone(String timezone) { this.timezone = timezone; }
    public String getCurrency() { return currency; }
    public void setCurrency(String currency) { this.currency = currency; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public boolean isGeofenceEnabled() { return geofenceEnabled; }
    public void setGeofenceEnabled(boolean geofenceEnabled) { this.geofenceEnabled = geofenceEnabled; }
    public boolean isAllowGeofenceException() { return allowGeofenceException; }
    public void setAllowGeofenceException(boolean allowGeofenceException) { this.allowGeofenceException = allowGeofenceException; }
    public boolean isRequireFaceLiveness() { return requireFaceLiveness; }
    public void setRequireFaceLiveness(boolean requireFaceLiveness) { this.requireFaceLiveness = requireFaceLiveness; }
    public BigDecimal getFaceMatchThreshold() { return faceMatchThreshold; }
    public void setFaceMatchThreshold(BigDecimal faceMatchThreshold) { this.faceMatchThreshold = faceMatchThreshold; }
    public BigDecimal getFaceDetectionThreshold() { return faceDetectionThreshold; }
    public void setFaceDetectionThreshold(BigDecimal faceDetectionThreshold) { this.faceDetectionThreshold = faceDetectionThreshold; }
    public int getBiometricRetentionDays() { return biometricRetentionDays; }
    public void setBiometricRetentionDays(int biometricRetentionDays) { this.biometricRetentionDays = biometricRetentionDays; }
    public List<String> getEnabledPages() { return enabledPages != null ? enabledPages : ALL_TENANT_PAGES; }
    public void setEnabledPages(List<String> enabledPages) { this.enabledPages = enabledPages != null ? new ArrayList<>(enabledPages) : new ArrayList<>(ALL_TENANT_PAGES); }
    public boolean isPfEnabled() { return pfEnabled; }
    public void setPfEnabled(boolean pfEnabled) { this.pfEnabled = pfEnabled; }
    public boolean isEsiEnabled() { return esiEnabled; }
    public void setEsiEnabled(boolean esiEnabled) { this.esiEnabled = esiEnabled; }
    public BigDecimal getPfEmployeeRate() { return pfEmployeeRate; }
    public void setPfEmployeeRate(BigDecimal pfEmployeeRate) { this.pfEmployeeRate = pfEmployeeRate; }
    public BigDecimal getPfEmployerRate() { return pfEmployerRate; }
    public void setPfEmployerRate(BigDecimal pfEmployerRate) { this.pfEmployerRate = pfEmployerRate; }
    public BigDecimal getEsiEmployeeRate() { return esiEmployeeRate; }
    public void setEsiEmployeeRate(BigDecimal esiEmployeeRate) { this.esiEmployeeRate = esiEmployeeRate; }
    public BigDecimal getEsiEmployerRate() { return esiEmployerRate; }
    public void setEsiEmployerRate(BigDecimal esiEmployerRate) { this.esiEmployerRate = esiEmployerRate; }
    public BigDecimal getBasicSalaryPct() { return basicSalaryPct; }
    public void setBasicSalaryPct(BigDecimal basicSalaryPct) { this.basicSalaryPct = basicSalaryPct; }
    public Integer getMaxEmployeesOverride() { return maxEmployeesOverride; }
    public void setMaxEmployeesOverride(Integer maxEmployeesOverride) { this.maxEmployeesOverride = maxEmployeesOverride; }
    public String getLogoUrl() { return logoUrl; }
    public void setLogoUrl(String logoUrl) { this.logoUrl = logoUrl; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public Instant getDeletedAt() { return deletedAt; }
    public void setDeletedAt(Instant deletedAt) { this.deletedAt = deletedAt; }
}
