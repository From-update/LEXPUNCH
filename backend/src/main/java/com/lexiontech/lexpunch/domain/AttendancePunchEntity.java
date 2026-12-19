package com.lexiontech.lexpunch.domain;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

@Entity
@Table(name = "attendance_punches")
public class AttendancePunchEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "company_id", nullable = false)
    private UUID companyId;

    @Column(name = "attendance_id")
    private UUID attendanceId;

    @Column(name = "employee_id", nullable = false)
    private UUID employeeId;

    @Column(name = "branch_id")
    private UUID branchId;

    @Column(name = "device_id")
    private UUID deviceId;

    @Column(name = "geofence_id")
    private UUID geofenceId;

    @Column(name = "punch_type", nullable = false, length = 32)
    private String punchType;

    @Column(name = "idempotency_key", nullable = false, length = 120)
    private String idempotencyKey;

    @Column(name = "server_timestamp", nullable = false)
    private Instant serverTimestamp = Instant.now();

    @Column(name = "client_captured_at")
    private Instant clientCapturedAt;

    @Column(name = "is_offline_sync", nullable = false)
    private boolean offlineSync = false;

    @Column(name = "offline_delay_seconds")
    private Integer offlineDelaySeconds;

    @Column(name = "verification_method", nullable = false, length = 32)
    private String verificationMethod;

    @Column(name = "face_verified", nullable = false)
    private boolean faceVerified = false;

    @Column(name = "face_confidence", precision = 5, scale = 4)
    private BigDecimal faceConfidence;

    @Column(name = "liveness_passed", nullable = false)
    private boolean livenessPassed = false;

    @Column(name = "liveness_score", precision = 5, scale = 4)
    private BigDecimal livenessScore;

    @Column(name = "face_provider", length = 64)
    private String faceProvider;

    @Column(precision = 10, scale = 7)
    private BigDecimal latitude;

    @Column(precision = 10, scale = 7)
    private BigDecimal longitude;

    @Column(name = "gps_accuracy_meters", precision = 8, scale = 2)
    private BigDecimal gpsAccuracyMeters;

    @Column(name = "distance_from_geofence_meters", precision = 10, scale = 2)
    private BigDecimal distanceFromGeofenceMeters;

    @Column(name = "geofence_passed", nullable = false)
    private boolean geofencePassed = false;

    @Column(name = "mock_location_detected", nullable = false)
    private boolean mockLocationDetected = false;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "suspicious_flags", columnDefinition = "jsonb")
    private Map<String, Object> suspiciousFlags;

    @Column(name = "approval_status", nullable = false, length = 32)
    private String approvalStatus = "APPROVED";

    @Column(name = "rejection_reason", columnDefinition = "text")
    private String rejectionReason;

    @Column(name = "snapshot_media_path", length = 500)
    private String snapshotMediaPath;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    public UUID getId() { return id; }
    public UUID getCompanyId() { return companyId; }
    public void setCompanyId(UUID companyId) { this.companyId = companyId; }
    public UUID getAttendanceId() { return attendanceId; }
    public void setAttendanceId(UUID attendanceId) { this.attendanceId = attendanceId; }
    public UUID getEmployeeId() { return employeeId; }
    public void setEmployeeId(UUID employeeId) { this.employeeId = employeeId; }
    public UUID getBranchId() { return branchId; }
    public void setBranchId(UUID branchId) { this.branchId = branchId; }
    public UUID getDeviceId() { return deviceId; }
    public void setDeviceId(UUID deviceId) { this.deviceId = deviceId; }
    public UUID getGeofenceId() { return geofenceId; }
    public void setGeofenceId(UUID geofenceId) { this.geofenceId = geofenceId; }
    public String getPunchType() { return punchType; }
    public void setPunchType(String punchType) { this.punchType = punchType; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public void setIdempotencyKey(String idempotencyKey) { this.idempotencyKey = idempotencyKey; }
    public Instant getServerTimestamp() { return serverTimestamp; }
    public void setServerTimestamp(Instant serverTimestamp) { this.serverTimestamp = serverTimestamp; }
    public Instant getClientCapturedAt() { return clientCapturedAt; }
    public void setClientCapturedAt(Instant clientCapturedAt) { this.clientCapturedAt = clientCapturedAt; }
    public boolean isOfflineSync() { return offlineSync; }
    public void setOfflineSync(boolean offlineSync) { this.offlineSync = offlineSync; }
    public Integer getOfflineDelaySeconds() { return offlineDelaySeconds; }
    public void setOfflineDelaySeconds(Integer offlineDelaySeconds) { this.offlineDelaySeconds = offlineDelaySeconds; }
    public String getVerificationMethod() { return verificationMethod; }
    public void setVerificationMethod(String verificationMethod) { this.verificationMethod = verificationMethod; }
    public boolean isFaceVerified() { return faceVerified; }
    public void setFaceVerified(boolean faceVerified) { this.faceVerified = faceVerified; }
    public BigDecimal getFaceConfidence() { return faceConfidence; }
    public void setFaceConfidence(BigDecimal faceConfidence) { this.faceConfidence = faceConfidence; }
    public boolean isLivenessPassed() { return livenessPassed; }
    public void setLivenessPassed(boolean livenessPassed) { this.livenessPassed = livenessPassed; }
    public BigDecimal getLivenessScore() { return livenessScore; }
    public void setLivenessScore(BigDecimal livenessScore) { this.livenessScore = livenessScore; }
    public String getFaceProvider() { return faceProvider; }
    public void setFaceProvider(String faceProvider) { this.faceProvider = faceProvider; }
    public BigDecimal getLatitude() { return latitude; }
    public void setLatitude(BigDecimal latitude) { this.latitude = latitude; }
    public BigDecimal getLongitude() { return longitude; }
    public void setLongitude(BigDecimal longitude) { this.longitude = longitude; }
    public BigDecimal getGpsAccuracyMeters() { return gpsAccuracyMeters; }
    public void setGpsAccuracyMeters(BigDecimal gpsAccuracyMeters) { this.gpsAccuracyMeters = gpsAccuracyMeters; }
    public BigDecimal getDistanceFromGeofenceMeters() { return distanceFromGeofenceMeters; }
    public void setDistanceFromGeofenceMeters(BigDecimal distanceFromGeofenceMeters) { this.distanceFromGeofenceMeters = distanceFromGeofenceMeters; }
    public boolean isGeofencePassed() { return geofencePassed; }
    public void setGeofencePassed(boolean geofencePassed) { this.geofencePassed = geofencePassed; }
    public boolean isMockLocationDetected() { return mockLocationDetected; }
    public void setMockLocationDetected(boolean mockLocationDetected) { this.mockLocationDetected = mockLocationDetected; }
    public Map<String, Object> getSuspiciousFlags() { return suspiciousFlags; }
    public void setSuspiciousFlags(Map<String, Object> suspiciousFlags) { this.suspiciousFlags = suspiciousFlags; }
    public String getApprovalStatus() { return approvalStatus; }
    public void setApprovalStatus(String approvalStatus) { this.approvalStatus = approvalStatus; }
    public String getRejectionReason() { return rejectionReason; }
    public void setRejectionReason(String rejectionReason) { this.rejectionReason = rejectionReason; }
    public String getSnapshotMediaPath() { return snapshotMediaPath; }
    public void setSnapshotMediaPath(String snapshotMediaPath) { this.snapshotMediaPath = snapshotMediaPath; }
    public Instant getCreatedAt() { return createdAt; }
}
