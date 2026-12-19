package com.lexiontech.lexpunch.service;

import com.lexiontech.lexpunch.common.BusinessRuleException;
import com.lexiontech.lexpunch.common.PageResponse;
import com.lexiontech.lexpunch.common.ResourceNotFoundException;
import com.lexiontech.lexpunch.domain.*;
import com.lexiontech.lexpunch.dto.AttendanceDtos.*;
import com.lexiontech.lexpunch.dto.BiometricDtos.FaceVerificationResultDto;
import com.lexiontech.lexpunch.repository.*;
import com.lexiontech.lexpunch.security.TenantContext;
import com.lexiontech.lexpunch.security.TenantGuard;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;

import java.math.BigDecimal;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;

@Service
public class AttendanceService {

    private static final DateTimeFormatter LOCAL_TS_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss z");

    private final AttendanceRepository attendanceRepository;
    private final AttendancePunchRepository punchRepository;
    private final AttendanceExceptionRepository exceptionRepository;
    private final AttendanceCorrectionRepository correctionRepository;
    private final EmployeeRepository employeeRepository;
    private final CompanyRepository companyRepository;
    private final BranchRepository branchRepository;
    private final DepartmentRepository departmentRepository;
    private final DeviceRepository deviceRepository;
    private final ShiftRepository shiftRepository;
    private final ShiftGeofenceService shiftGeofenceService;
    private final FaceBiometricService faceBiometricService;
    private final MediaArchiveService mediaArchiveService;
    private final NotificationService notificationService;
    private final TenantGuard tenantGuard;
    private final AuditService auditService;

    public AttendanceService(
        AttendanceRepository attendanceRepository,
        AttendancePunchRepository punchRepository,
        AttendanceExceptionRepository exceptionRepository,
        AttendanceCorrectionRepository correctionRepository,
        EmployeeRepository employeeRepository,
        CompanyRepository companyRepository,
        BranchRepository branchRepository,
        DepartmentRepository departmentRepository,
        DeviceRepository deviceRepository,
        ShiftRepository shiftRepository,
        ShiftGeofenceService shiftGeofenceService,
        FaceBiometricService faceBiometricService,
        MediaArchiveService mediaArchiveService,
        NotificationService notificationService,
        TenantGuard tenantGuard,
        AuditService auditService
    ) {
        this.attendanceRepository = attendanceRepository;
        this.punchRepository = punchRepository;
        this.exceptionRepository = exceptionRepository;
        this.correctionRepository = correctionRepository;
        this.employeeRepository = employeeRepository;
        this.companyRepository = companyRepository;
        this.branchRepository = branchRepository;
        this.departmentRepository = departmentRepository;
        this.deviceRepository = deviceRepository;
        this.shiftRepository = shiftRepository;
        this.shiftGeofenceService = shiftGeofenceService;
        this.faceBiometricService = faceBiometricService;
        this.mediaArchiveService = mediaArchiveService;
        this.notificationService = notificationService;
        this.tenantGuard = tenantGuard;
        this.auditService = auditService;
    }

    @Transactional
    public PunchResponseDto checkIn(PunchRequest req) {
        return handleVerifiedPunch("CHECK_IN", req);
    }

    @Transactional
    public PunchResponseDto checkOut(PunchRequest req) {
        return handleVerifiedPunch("CHECK_OUT", req);
    }

    private PunchResponseDto handleVerifiedPunch(String punchType, PunchRequest req) {
        UUID companyId = tenantGuard.requireCompanyId();
        UUID employeeId = tenantGuard.requireEmployeeId();

        // 1. Idempotency check
        Optional<AttendancePunchEntity> existingPunch = punchRepository.findByCompanyIdAndIdempotencyKey(companyId, req.idempotencyKey());
        if (existingPunch.isPresent()) {
            return buildExistingPunchResponse(existingPunch.get(), companyId);
        }

        // 2. Validate company, employee, device eligibility
        CompanyEntity company = companyRepository.findByIdAndDeletedAtIsNull(companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Company not found."));
        if (!"ACTIVE".equals(company.getStatus()) && !"TRIAL".equals(company.getStatus())) {
            throw new BusinessRuleException(HttpStatus.FORBIDDEN, "ACCOUNT_INACTIVE", "Company account is inactive.");
        }

        EmployeeEntity emp = employeeRepository.findByIdAndCompanyIdAndDeletedAtIsNull(employeeId, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Employee profile not found."));
        if (!"ACTIVE".equals(emp.getStatus())) {
            throw new BusinessRuleException(HttpStatus.FORBIDDEN, "ACCOUNT_INACTIVE", "Employee account is inactive.");
        }

        UUID deviceId = validateDeviceIfPresent(companyId, employeeId, req.deviceIdentifier());
        ZoneId zone = safeZone(company.getTimezone());
        Instant serverNow = Instant.now();
        LocalDate localToday = serverNow.atZone(zone).toLocalDate();

        // 3. Resolve attendance row (handling overnight shifts on CHECK_OUT)
        AttendanceEntity attendance = resolveAttendanceRecordForPunch(companyId, emp, punchType, localToday);
        validatePunchSequence(attendance, punchType);

        // 4. Server-authoritative biometric face + liveness verification
        FaceVerificationResultDto faceRes = faceBiometricService.verifyEmployeeFace(
            companyId, employeeId, req.framesB64(), req.challengeType(), req.livenessSessionId()
        );
        if ("REJECTED".equals(faceRes.decision())) {
            String code = faceRes.failureCode() != null ? faceRes.failureCode() : "FACE_VERIFICATION_FAILED";
            throw new BusinessRuleException(HttpStatus.UNPROCESSABLE_ENTITY, code, faceRes.message());
        }

        // 5. GPS & Geofence evaluation
        ShiftGeofenceService.GeofenceCheckResult geo = shiftGeofenceService.evaluateLocation(
            companyId, emp.getBranchId(), req.latitude(), req.longitude(), req.gpsAccuracyMeters()
        );
        boolean mockDetected = Boolean.TRUE.equals(req.mockLocationDetected());
        Map<String, Object> suspiciousFlags = new LinkedHashMap<>();
        if (mockDetected) suspiciousFlags.put("mockLocationDetected", true);
        if (!geo.accuracyAcceptable()) suspiciousFlags.put("poorGpsAccuracyMeters", req.gpsAccuracyMeters());
        if (!geo.passed()) suspiciousFlags.put("outsideGeofenceMeters", geo.nearestDistanceMeters());

        boolean geofenceRequired = company.isGeofenceEnabled();
        boolean needsException = "MANUAL_REVIEW".equals(faceRes.decision())
            || mockDetected
            || (geofenceRequired && !geo.passed())
            || !geo.accuracyAcceptable();

        if (needsException) {
            boolean allowException = company.isAllowGeofenceException()
                && (geo.matchedGeofence() == null || geo.matchedGeofence().isAllowExceptionRequest());

            if (mockDetected && !allowException) {
                throw new BusinessRuleException("MOCK_LOCATION_REJECTED", "Mock or spoofed GPS location detected.");
            }
            if (geofenceRequired && !geo.passed() && (req.exceptionReason() == null || req.exceptionReason().isBlank())) {
                if (!allowException) {
                    throw new BusinessRuleException("OUTSIDE_GEOFENCE",
                        "You are " + Math.round(geo.nearestDistanceMeters()) + "m from the office geofence.");
                }
                throw new BusinessRuleException("OUTSIDE_GEOFENCE_REASON_REQUIRED",
                    "Outside allowed office radius (" + Math.round(geo.nearestDistanceMeters())
                    + "m). Provide an exception reason to submit for review.");
            }
        }

        // 6. Persist attendance summary (if new) + immutable punch record
        ShiftEntity shift = shiftGeofenceService.resolveEmployeeShift(companyId, emp,
            attendance != null ? attendance.getAttendanceDate() : localToday);
        if (attendance == null) {
            attendance = new AttendanceEntity();
            attendance.setCompanyId(companyId);
            attendance.setEmployeeId(employeeId);
            attendance.setBranchId(emp.getBranchId());
            attendance.setShiftId(shift != null ? shift.getId() : null);
            attendance.setAttendanceDate(localToday);
            attendance.setStatus(needsException ? "UNDER_REVIEW" : "PRESENT");
            attendance.setCurrentPunchState("NOT_CHECKED_IN");
            attendance = attendanceRepository.save(attendance);
        }

        String approvalStatus = needsException ? "UNDER_REVIEW" : "APPROVED";

        AttendancePunchEntity punch = new AttendancePunchEntity();
        punch.setCompanyId(companyId);
        punch.setAttendanceId(attendance.getId());
        punch.setEmployeeId(employeeId);
        punch.setBranchId(emp.getBranchId());
        punch.setDeviceId(deviceId);
        punch.setGeofenceId(geo.matchedGeofence() != null ? geo.matchedGeofence().getId() : null);
        punch.setPunchType(punchType);
        punch.setIdempotencyKey(req.idempotencyKey());
        punch.setServerTimestamp(serverNow);
        punch.setClientCapturedAt(serverNow);
        punch.setOfflineSync(false);
        punch.setVerificationMethod("FACE_AND_GPS");
        punch.setFaceVerified(faceRes.matched());
        punch.setFaceConfidence(BigDecimal.valueOf(faceRes.confidence()));
        punch.setLivenessPassed(faceRes.livenessPassed());
        punch.setLivenessScore(BigDecimal.valueOf(faceRes.livenessScore()));
        punch.setFaceProvider(faceRes.provider());
        punch.setLatitude(BigDecimal.valueOf(req.latitude()));
        punch.setLongitude(BigDecimal.valueOf(req.longitude()));
        punch.setGpsAccuracyMeters(BigDecimal.valueOf(req.gpsAccuracyMeters()));
        punch.setDistanceFromGeofenceMeters(BigDecimal.valueOf(geo.nearestDistanceMeters()));
        punch.setGeofencePassed(geo.passed());
        punch.setMockLocationDetected(mockDetected);
        if (!suspiciousFlags.isEmpty()) punch.setSuspiciousFlags(suspiciousFlags);
        String snapshotKey = mediaArchiveService.storeCapturedFace(
            companyId, emp, punchType.toLowerCase(), faceRes.compressedImageB64(),
            req.framesB64() != null && !req.framesB64().isEmpty() ? req.framesB64().get(0) : null
        );
        punch.setSnapshotMediaPath(snapshotKey);
        punch.setApprovalStatus(approvalStatus);
        punch = punchRepository.save(punch);

        if (needsException) {
            AttendanceExceptionEntity ex = new AttendanceExceptionEntity();
            ex.setCompanyId(companyId);
            ex.setEmployeeId(employeeId);
            ex.setAttendanceId(attendance.getId());
            ex.setPunchId(punch.getId());
            ex.setExceptionType(mockDetected ? "SUSPICIOUS_GPS"
                : (!geo.passed() ? "OUTSIDE_GEOFENCE"
                : ("MANUAL_REVIEW".equals(faceRes.decision()) ? "FACE_VERIFICATION_FAILED" : "SUSPICIOUS_GPS")));
            ex.setRequestedPunchType(punchType);
            ex.setRequestedTimestamp(serverNow);
            ex.setReason(req.exceptionReason() != null && !req.exceptionReason().isBlank()
                ? req.exceptionReason() : "Automatic exception triggered by verification rules");
            ex.setEvidenceMetadata(Map.of(
                "distanceMeters", geo.nearestDistanceMeters(),
                "gpsAccuracyMeters", req.gpsAccuracyMeters(),
                "faceConfidence", faceRes.confidence(),
                "mockLocationDetected", mockDetected
            ));
            exceptionRepository.save(ex);
        }

        // Update state & recalculate metrics
        attendance.setCurrentPunchState("CHECK_IN".equals(punchType) ? "CHECKED_IN" : "CHECKED_OUT");
        recalculateAttendance(attendance, shift, zone);
        if (needsException) {
            attendance.setStatus("UNDER_REVIEW");
        }
        attendance = attendanceRepository.save(attendance);

        auditService.record(companyId, "ATTENDANCE_" + punchType, "ATTENDANCE_PUNCH", punch.getId(), null,
            Map.of("approvalStatus", approvalStatus, "faceConfidence", faceRes.confidence(), "distanceMeters", geo.nearestDistanceMeters()),
            null);

        String localTs = serverNow.atZone(zone).format(LOCAL_TS_FMT);
        return new PunchResponseDto(
            punch.getId(), attendance.getId(), punchType, approvalStatus,
            attendance.getCurrentPunchState(), serverNow, localTs,
            faceRes.matched(), faceRes.confidence(), faceRes.livenessPassed(),
            geo.passed(), geo.nearestDistanceMeters(), needsException,
            needsException
                ? "Punch recorded and sent for manager review."
                : ("CHECK_IN".equals(punchType) ? "Checked in successfully." : "Checked out successfully.")
        );
    }

    @Transactional
    public PunchResponseDto recordBreak(BreakRequest req) {
        UUID companyId = tenantGuard.requireCompanyId();
        UUID employeeId = tenantGuard.requireEmployeeId();

        Optional<AttendancePunchEntity> existing = punchRepository.findByCompanyIdAndIdempotencyKey(companyId, req.idempotencyKey());
        if (existing.isPresent()) {
            return buildExistingPunchResponse(existing.get(), companyId);
        }

        String action = req.action().trim().toUpperCase();
        if (!"BREAK_START".equals(action) && !"BREAK_END".equals(action)) {
            throw new BusinessRuleException("INVALID_BREAK_ACTION", "Action must be BREAK_START or BREAK_END.");
        }

        CompanyEntity company = companyRepository.findByIdAndDeletedAtIsNull(companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Company not found."));
        EmployeeEntity emp = employeeRepository.findByIdAndCompanyIdAndDeletedAtIsNull(employeeId, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Employee profile not found."));
        ZoneId zone = safeZone(company.getTimezone());
        Instant now = Instant.now();
        LocalDate localToday = now.atZone(zone).toLocalDate();

        AttendanceEntity attendance = resolveAttendanceRecordForPunch(companyId, emp, action, localToday);
        validatePunchSequence(attendance, action);

        UUID deviceId = validateDeviceIfPresent(companyId, employeeId, req.deviceIdentifier());
        ShiftEntity shift = shiftGeofenceService.resolveEmployeeShift(companyId, emp, attendance.getAttendanceDate());

        AttendancePunchEntity punch = new AttendancePunchEntity();
        punch.setCompanyId(companyId);
        punch.setAttendanceId(attendance.getId());
        punch.setEmployeeId(employeeId);
        punch.setBranchId(emp.getBranchId());
        punch.setDeviceId(deviceId);
        punch.setPunchType(action);
        punch.setIdempotencyKey(req.idempotencyKey());
        punch.setServerTimestamp(now);
        punch.setClientCapturedAt(now);
        punch.setVerificationMethod("FACE_AND_GPS");
        if (req.latitude() != null) punch.setLatitude(BigDecimal.valueOf(req.latitude()));
        if (req.longitude() != null) punch.setLongitude(BigDecimal.valueOf(req.longitude()));
        if (req.gpsAccuracyMeters() != null) punch.setGpsAccuracyMeters(BigDecimal.valueOf(req.gpsAccuracyMeters()));
        punch.setGeofencePassed(true);
        punch.setApprovalStatus("APPROVED");
        punch = punchRepository.save(punch);

        attendance.setCurrentPunchState("BREAK_START".equals(action) ? "ON_BREAK" : "CHECKED_IN");
        recalculateAttendance(attendance, shift, zone);
        attendance = attendanceRepository.save(attendance);

        return new PunchResponseDto(
            punch.getId(), attendance.getId(), action, "APPROVED", attendance.getCurrentPunchState(),
            now, now.atZone(zone).format(LOCAL_TS_FMT), false, null, false, true, 0.0, false,
            "BREAK_START".equals(action) ? "Break started." : "Break ended."
        );
    }

    @Transactional
    public List<OfflineSyncItemResult> syncOfflinePunches(OfflineSyncRequest req) {
        UUID companyId = tenantGuard.requireCompanyId();
        UUID employeeId = tenantGuard.requireEmployeeId();

        CompanyEntity company = companyRepository.findByIdAndDeletedAtIsNull(companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Company not found."));
        EmployeeEntity emp = employeeRepository.findByIdAndCompanyIdAndDeletedAtIsNull(employeeId, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Employee profile not found."));
        ZoneId zone = safeZone(company.getTimezone());

        List<OfflineSyncItemResult> results = new ArrayList<>();
        List<OfflinePunchItem> sorted = new ArrayList<>(req.items());
        sorted.sort(Comparator.comparing(OfflinePunchItem::clientCapturedAt));

        for (OfflinePunchItem item : sorted) {
            Optional<AttendancePunchEntity> dup = punchRepository.findByCompanyIdAndIdempotencyKey(companyId, item.idempotencyKey());
            if (dup.isPresent()) {
                results.add(new OfflineSyncItemResult(item.idempotencyKey(), "DUPLICATE", "Already synchronized.", dup.get().getId()));
                continue;
            }

            String punchType = item.punchType().trim().toUpperCase();
            if (!List.of("CHECK_IN", "CHECK_OUT", "BREAK_START", "BREAK_END").contains(punchType)) {
                results.add(new OfflineSyncItemResult(item.idempotencyKey(), "REJECTED", "Unsupported punch type: " + punchType, null));
                continue;
            }

            Instant serverNow = Instant.now();
            long delaySec = Math.max(0, Duration.between(item.clientCapturedAt(), serverNow).getSeconds());
            if (item.clientCapturedAt().isAfter(serverNow.plusSeconds(120))) {
                results.add(new OfflineSyncItemResult(item.idempotencyKey(), "REJECTED", "Client capture timestamp is in the future.", null));
                continue;
            }

            // Evaluate face evidence if present, otherwise NEVER auto-approve
            boolean faceMatched = false;
            double faceConf = 0.0;
            boolean livenessOk = false;
            String faceProvider = null;
            String compressedB64 = null;
            if (item.framesB64() != null && !item.framesB64().isEmpty()) {
                try {
                    FaceVerificationResultDto fr = faceBiometricService.verifyEmployeeFace(
                        companyId, employeeId, item.framesB64(), "OFFLINE_CAPTURE", null
                    );
                    faceMatched = fr.matched();
                    faceConf = fr.confidence();
                    livenessOk = fr.livenessPassed();
                    faceProvider = fr.provider();
                    compressedB64 = fr.compressedImageB64();
                } catch (Exception ignored) {
                    faceMatched = false;
                }
            }

            ShiftGeofenceService.GeofenceCheckResult geo = shiftGeofenceService.evaluateLocation(
                companyId, emp.getBranchId(), item.latitude(), item.longitude(), item.gpsAccuracyMeters()
            );
            boolean mockDetected = Boolean.TRUE.equals(item.mockLocationDetected());

            // CRITICAL RULE: Offline punches are NEVER auto-approved without full verified evidence
            // and timely sync; delayed or unverified offline punches go to UNDER_REVIEW.
            boolean delayed = delaySec > 300;
            boolean fullyVerified = faceMatched && livenessOk && geo.passed() && geo.accuracyAcceptable() && !mockDetected && !delayed;
            String approvalStatus = fullyVerified ? "APPROVED" : "UNDER_REVIEW";

            LocalDate captureDate = item.clientCapturedAt().atZone(zone).toLocalDate();
            AttendanceEntity att = attendanceRepository.findForUpdate(companyId, employeeId, captureDate).orElse(null);
            ShiftEntity shift = shiftGeofenceService.resolveEmployeeShift(companyId, emp, captureDate);
            if (att == null) {
                att = new AttendanceEntity();
                att.setCompanyId(companyId);
                att.setEmployeeId(employeeId);
                att.setBranchId(emp.getBranchId());
                att.setShiftId(shift != null ? shift.getId() : null);
                att.setAttendanceDate(captureDate);
                att.setStatus(fullyVerified ? "PRESENT" : "UNDER_REVIEW");
                att.setCurrentPunchState("NOT_CHECKED_IN");
                att = attendanceRepository.save(att);
            }

            AttendancePunchEntity punch = new AttendancePunchEntity();
            punch.setCompanyId(companyId);
            punch.setAttendanceId(att.getId());
            punch.setEmployeeId(employeeId);
            punch.setBranchId(emp.getBranchId());
            punch.setGeofenceId(geo.matchedGeofence() != null ? geo.matchedGeofence().getId() : null);
            punch.setPunchType(punchType);
            punch.setIdempotencyKey(item.idempotencyKey());
            punch.setServerTimestamp(serverNow);
            punch.setClientCapturedAt(item.clientCapturedAt());
            punch.setOfflineSync(true);
            punch.setOfflineDelaySeconds((int) delaySec);
            punch.setVerificationMethod("OFFLINE_QUEUED");
            punch.setFaceVerified(faceMatched);
            punch.setFaceConfidence(BigDecimal.valueOf(faceConf));
            punch.setLivenessPassed(livenessOk);
            punch.setFaceProvider(faceProvider);
            punch.setLatitude(BigDecimal.valueOf(item.latitude()));
            punch.setLongitude(BigDecimal.valueOf(item.longitude()));
            punch.setGpsAccuracyMeters(BigDecimal.valueOf(item.gpsAccuracyMeters()));
            punch.setDistanceFromGeofenceMeters(BigDecimal.valueOf(geo.nearestDistanceMeters()));
            punch.setGeofencePassed(geo.passed());
            punch.setMockLocationDetected(mockDetected);
            punch.setSuspiciousFlags(Map.of("offlineDelaySeconds", delaySec, "delayed", delayed, "faceVerified", faceMatched));
            if (item.framesB64() != null && !item.framesB64().isEmpty()) {
                punch.setSnapshotMediaPath(mediaArchiveService.storeCapturedFace(
                    companyId, emp, punchType.toLowerCase(), compressedB64, item.framesB64().get(0)
                ));
            }
            punch.setApprovalStatus(approvalStatus);
            punch = punchRepository.save(punch);

            if (!fullyVerified) {
                AttendanceExceptionEntity ex = new AttendanceExceptionEntity();
                ex.setCompanyId(companyId);
                ex.setEmployeeId(employeeId);
                ex.setAttendanceId(att.getId());
                ex.setPunchId(punch.getId());
                ex.setExceptionType("OFFLINE_DELAYED_SYNC");
                ex.setRequestedPunchType(punchType);
                ex.setRequestedTimestamp(item.clientCapturedAt());
                ex.setReason(item.notes() != null && !item.notes().isBlank() ? item.notes() : "Offline punch queued during connectivity loss");
                ex.setEvidenceMetadata(Map.of(
                    "delaySeconds", delaySec,
                    "faceVerified", faceMatched,
                    "geofencePassed", geo.passed(),
                    "distanceMeters", geo.nearestDistanceMeters()
                ));
                exceptionRepository.save(ex);
                att.setStatus("UNDER_REVIEW");
            }
            if ("CHECK_IN".equals(punchType)) att.setCurrentPunchState("CHECKED_IN");
            else if ("CHECK_OUT".equals(punchType)) att.setCurrentPunchState("CHECKED_OUT");
            else if ("BREAK_START".equals(punchType)) att.setCurrentPunchState("ON_BREAK");
            else if ("BREAK_END".equals(punchType)) att.setCurrentPunchState("CHECKED_IN");

            recalculateAttendance(att, shift, zone);
            if (!fullyVerified) att.setStatus("UNDER_REVIEW");
            attendanceRepository.save(att);

            results.add(new OfflineSyncItemResult(
                item.idempotencyKey(),
                fullyVerified ? "SYNCED" : "UNDER_REVIEW",
                fullyVerified ? "Offline punch verified and synced." : "Offline punch synced and queued for manager review.",
                punch.getId()
            ));
        }

        return results;
    }

    @Transactional
    public AttendanceExceptionDto submitManualAttendanceRequest(ManualAttendanceRequest req) {
        UUID companyId = tenantGuard.requireCompanyId();
        UUID employeeId = tenantGuard.requireEmployeeId();

        EmployeeEntity emp = employeeRepository.findByIdAndCompanyIdAndDeletedAtIsNull(employeeId, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Employee profile not found."));
        if (!emp.isManualAttendanceAllowed()) {
            throw new BusinessRuleException(HttpStatus.FORBIDDEN, "MANUAL_ATTENDANCE_DISABLED",
                "Manual attendance requests are not enabled for your profile.");
        }

        AttendanceExceptionEntity ex = new AttendanceExceptionEntity();
        ex.setCompanyId(companyId);
        ex.setEmployeeId(employeeId);
        ex.setExceptionType("MANUAL_ATTENDANCE_REQUEST");
        ex.setRequestedPunchType(req.punchType().toUpperCase());
        ex.setRequestedTimestamp(req.requestedTimestamp());
        ex.setReason(req.reason().trim());
        Map<String, Object> meta = new LinkedHashMap<>();
        if (req.failureContext() != null) meta.put("failureContext", req.failureContext());
        if (req.latitude() != null) meta.put("latitude", req.latitude());
        if (req.longitude() != null) meta.put("longitude", req.longitude());
        ex.setEvidenceMetadata(meta);
        ex = exceptionRepository.save(ex);

        auditService.record(companyId, "MANUAL_ATTENDANCE_REQUESTED", "ATTENDANCE_EXCEPTION", ex.getId(), null,
            Map.of("punchType", ex.getRequestedPunchType(), "employeeId", employeeId.toString()), req.reason());
        return toExceptionDto(ex);
    }

    @Transactional
    public AttendanceExceptionDto reviewException(UUID exceptionId, ExceptionReviewRequest req) {
        UUID companyId = tenantGuard.requireCompanyId();
        AttendanceExceptionEntity ex = exceptionRepository.findByIdAndCompanyId(exceptionId, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Attendance exception not found."));
        if (!"PENDING".equals(ex.getStatus())) {
            throw new BusinessRuleException("EXCEPTION_ALREADY_REVIEWED", "Exception has already been reviewed.");
        }

        String decision = req.decision().trim().toUpperCase();
        if (!"APPROVED".equals(decision) && !"REJECTED".equals(decision)) {
            throw new BusinessRuleException("INVALID_DECISION", "Decision must be APPROVED or REJECTED.");
        }

        ex.setStatus(decision);
        ex.setReviewedBy(TenantContext.getUserId());
        ex.setReviewedAt(Instant.now());
        ex.setReviewerRemarks(req.remarks());
        ex = exceptionRepository.save(ex);

        CompanyEntity company = companyRepository.findByIdAndDeletedAtIsNull(companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Company not found."));
        ZoneId zone = safeZone(company.getTimezone());
        EmployeeEntity emp = employeeRepository.findByIdAndCompanyIdAndDeletedAtIsNull(ex.getEmployeeId(), companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Employee not found."));

        if ("MANUAL_ATTENDANCE_REQUEST".equals(ex.getExceptionType()) && "APPROVED".equals(decision)) {
            Instant ts = ex.getRequestedTimestamp() != null ? ex.getRequestedTimestamp() : Instant.now();
            LocalDate date = ts.atZone(zone).toLocalDate();
            AttendanceEntity att = attendanceRepository.findForUpdate(companyId, emp.getId(), date).orElse(null);
            ShiftEntity shift = shiftGeofenceService.resolveEmployeeShift(companyId, emp, date);
            if (att == null) {
                att = new AttendanceEntity();
                att.setCompanyId(companyId);
                att.setEmployeeId(emp.getId());
                att.setBranchId(emp.getBranchId());
                att.setShiftId(shift != null ? shift.getId() : null);
                att.setAttendanceDate(date);
                att.setStatus("PRESENT");
                att = attendanceRepository.save(att);
            }
            String pType = ex.getRequestedPunchType() != null ? ex.getRequestedPunchType() : "CHECK_IN";
            AttendancePunchEntity manualPunch = new AttendancePunchEntity();
            manualPunch.setCompanyId(companyId);
            manualPunch.setAttendanceId(att.getId());
            manualPunch.setEmployeeId(emp.getId());
            manualPunch.setBranchId(emp.getBranchId());
            manualPunch.setPunchType(pType);
            manualPunch.setIdempotencyKey("manual-" + ex.getId());
            manualPunch.setServerTimestamp(ts);
            manualPunch.setClientCapturedAt(ts);
            manualPunch.setVerificationMethod("MANUAL_EXCEPTION");
            manualPunch.setApprovalStatus("APPROVED");
            punchRepository.save(manualPunch);

            att.setCurrentPunchState("CHECK_IN".equals(pType) ? "CHECKED_IN" : "CHECKED_OUT");
            recalculateAttendance(att, shift, zone);
            attendanceRepository.save(att);
            ex.setAttendanceId(att.getId());
            exceptionRepository.save(ex);
        } else if (ex.getAttendanceId() != null) {
            attendanceRepository.findByIdAndCompanyId(ex.getAttendanceId(), companyId).ifPresent(att -> {
                if ("APPROVED".equals(decision)) {
                    ShiftEntity shift = att.getShiftId() != null
                        ? shiftRepository.findByIdAndCompanyIdAndDeletedAtIsNull(att.getShiftId(), companyId).orElse(null)
                        : null;
                    recalculateAttendance(att, shift, zone);
                } else {
                    att.setStatus("REJECTED");
                }
                attendanceRepository.save(att);
            });
        }

        notificationService.sendToEmployeeUser(
            companyId, emp.getUserId(), emp.getId(),
            "Attendance Exception " + decision,
            "Your attendance exception (" + ex.getExceptionType() + ") was " + decision.toLowerCase() + ".",
            "ATTENDANCE", "ATTENDANCE_EXCEPTION", ex.getId()
        );

        auditService.record(companyId, "ATTENDANCE_EXCEPTION_" + decision, "ATTENDANCE_EXCEPTION", ex.getId(),
            Map.of("status", "PENDING"), Map.of("status", decision), req.remarks());

        return toExceptionDto(ex);
    }

    @Transactional
    public AttendanceSummaryDto correctAttendance(UUID attendanceId, AttendanceCorrectionRequest req) {
        UUID companyId = tenantGuard.requireCompanyId();
        UUID actorUserId = TenantContext.getUserId();

        AttendanceEntity att = attendanceRepository.findByIdAndCompanyId(attendanceId, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Attendance record not found."));

        CompanyEntity company = companyRepository.findByIdAndDeletedAtIsNull(companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Company not found."));
        ZoneId zone = safeZone(company.getTimezone());

        if (req.status() != null && !req.status().isBlank()) {
            recordCorrection(companyId, att, "status", att.getStatus(), req.status().toUpperCase(), req.reason(), actorUserId);
            att.setStatus(req.status().toUpperCase());
        }
        if (req.firstCheckInAt() != null) {
            recordCorrection(companyId, att, "first_check_in_at",
                att.getFirstCheckInAt() != null ? att.getFirstCheckInAt().toString() : null,
                req.firstCheckInAt().toString(), req.reason(), actorUserId);
            att.setFirstCheckInAt(req.firstCheckInAt());
        }
        if (req.lastCheckOutAt() != null) {
            recordCorrection(companyId, att, "last_check_out_at",
                att.getLastCheckOutAt() != null ? att.getLastCheckOutAt().toString() : null,
                req.lastCheckOutAt().toString(), req.reason(), actorUserId);
            att.setLastCheckOutAt(req.lastCheckOutAt());
        }
        if (req.totalBreakMinutes() != null) {
            recordCorrection(companyId, att, "total_break_minutes",
                String.valueOf(att.getTotalBreakMinutes()),
                String.valueOf(req.totalBreakMinutes()), req.reason(), actorUserId);
            att.setTotalBreakMinutes(req.totalBreakMinutes());
        }

        if (att.getFirstCheckInAt() != null && att.getLastCheckOutAt() != null) {
            int gross = (int) Math.max(0, Duration.between(att.getFirstCheckInAt(), att.getLastCheckOutAt()).toMinutes());
            att.setTotalWorkMinutes(Math.max(0, gross - att.getTotalBreakMinutes()));
        }

        att.setManualCorrected(true);
        att.setLastCorrectedBy(actorUserId);
        att.setLastCorrectedAt(Instant.now());
        att.setCorrectionReason(req.reason());
        att = attendanceRepository.save(att);

        auditService.record(companyId, "ATTENDANCE_CORRECTED", "ATTENDANCE", att.getId(), null,
            Map.of("status", att.getStatus(), "workMinutes", att.getTotalWorkMinutes()), req.reason());

        return toSummaryDto(att);
    }

    @Transactional(readOnly = true)
    public EmployeeAttendanceDashboardDto getMyDashboard() {
        UUID companyId = tenantGuard.requireCompanyId();
        UUID employeeId = tenantGuard.requireEmployeeId();

        CompanyEntity company = companyRepository.findByIdAndDeletedAtIsNull(companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Company not found."));
        EmployeeEntity emp = employeeRepository.findByIdAndCompanyIdAndDeletedAtIsNull(employeeId, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Employee profile not found."));
        ZoneId zone = safeZone(company.getTimezone());
        LocalDate today = LocalDate.now(zone);

        // Check active overnight shift from yesterday if open
        AttendanceEntity active = attendanceRepository
            .findByCompanyIdAndEmployeeIdAndAttendanceDate(companyId, employeeId, today)
            .orElse(null);
        if (active == null) {
            Optional<AttendanceEntity> yesterday = attendanceRepository
                .findByCompanyIdAndEmployeeIdAndAttendanceDate(companyId, employeeId, today.minusDays(1));
            if (yesterday.isPresent() && ("CHECKED_IN".equals(yesterday.get().getCurrentPunchState())
                || "ON_BREAK".equals(yesterday.get().getCurrentPunchState()))) {
                active = yesterday.get();
            }
        }

        ShiftEntity shift = shiftGeofenceService.resolveEmployeeShift(companyId, emp, today);
        ShiftDto shiftDto = shift != null ? shiftGeofenceService.toShiftDto(shift) : null;

        LocalDate monthStart = today.withDayOfMonth(1);
        List<AttendanceEntity> monthRows = attendanceRepository
            .findByCompanyIdAndEmployeeIdAndAttendanceDateBetweenOrderByAttendanceDateDesc(companyId, employeeId, monthStart, today);

        long presentDays = monthRows.stream().filter(a -> List.of("PRESENT", "LATE", "HALF_DAY").contains(a.getStatus())).count();
        long absentDays = monthRows.stream().filter(a -> "ABSENT".equals(a.getStatus())).count();
        long lateCount = monthRows.stream().filter(a -> "LATE".equals(a.getStatus()) || a.getLateMinutes() > 0).count();

        String branchName = emp.getBranchId() != null
            ? branchRepository.findByIdAndCompanyIdAndDeletedAtIsNull(emp.getBranchId(), companyId).map(BranchEntity::getName).orElse(null)
            : null;

        String punchState = active != null ? active.getCurrentPunchState() : "NOT_CHECKED_IN";
        String nextAction = switch (punchState) {
            case "NOT_CHECKED_IN" -> "CHECK_IN";
            case "CHECKED_IN" -> "CHECK_OUT";
            case "ON_BREAK" -> "BREAK_END";
            default -> "COMPLETED";
        };

        return new EmployeeAttendanceDashboardDto(
            emp.getId(), emp.getEmployeeCode(), emp.getFullName(), company.getName(), company.getTimezone(),
            branchName, today, shiftDto,
            active != null ? active.getStatus() : "NOT_CHECKED_IN",
            punchState,
            active != null ? active.getFirstCheckInAt() : null,
            active != null ? active.getLastCheckOutAt() : null,
            active != null ? active.getTotalWorkMinutes() : 0,
            active != null ? active.getTotalBreakMinutes() : 0,
            active != null ? active.getLateMinutes() : 0,
            active != null ? active.getOvertimeMinutes() : 0,
            presentDays, absentDays, lateCount, nextAction
        );
    }

    @Transactional(readOnly = true)
    public PageResponse<AttendanceSummaryDto> searchAttendance(
        UUID employeeId, UUID branchId, UUID departmentId, String status,
        LocalDate fromDate, LocalDate toDate, String search, Pageable pageable
    ) {
        UUID companyId = tenantGuard.requireCompanyId();
        final UUID effectiveEmpId = (tenantGuard.hasRole("EMPLOYEE") && !tenantGuard.hasRole("COMPANY_ADMIN")
            && !tenantGuard.hasRole("HR_MANAGER") && !tenantGuard.hasRole("DEPARTMENT_MANAGER"))
            ? tenantGuard.requireEmployeeId()
            : employeeId;

        Specification<AttendanceEntity> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("companyId"), companyId));
            if (effectiveEmpId != null) {
                predicates.add(cb.equal(root.get("employeeId"), effectiveEmpId));
            }
            if (status != null && !status.isBlank()) {
                predicates.add(cb.equal(root.get("status"), status.trim().toUpperCase()));
            }
            if (fromDate != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("attendanceDate"), fromDate));
            }
            if (toDate != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("attendanceDate"), toDate));
            }
            if (branchId != null || departmentId != null || (search != null && !search.isBlank())) {
                Subquery<UUID> empSub = query.subquery(UUID.class);
                Root<EmployeeEntity> empRoot = empSub.from(EmployeeEntity.class);
                List<Predicate> empPreds = new ArrayList<>();
                empPreds.add(cb.equal(empRoot.get("companyId"), companyId));
                if (branchId != null) {
                    empPreds.add(cb.equal(empRoot.get("branchId"), branchId));
                }
                if (departmentId != null) {
                    empPreds.add(cb.equal(empRoot.get("departmentId"), departmentId));
                }
                if (search != null && !search.isBlank()) {
                    String pattern = "%" + search.trim().toLowerCase() + "%";
                    empPreds.add(cb.or(
                        cb.like(cb.lower(empRoot.get("firstName")), pattern),
                        cb.like(cb.lower(empRoot.get("lastName")), pattern),
                        cb.like(cb.lower(empRoot.get("employeeCode")), pattern)
                    ));
                }
                empSub.select(empRoot.get("id")).where(empPreds.toArray(Predicate[]::new));
                predicates.add(root.get("employeeId").in(empSub));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };

        Pageable sorted = pageable.getSort().isSorted()
            ? pageable
            : PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(),
                Sort.by(Sort.Order.desc("attendanceDate"), Sort.Order.desc("updatedAt")));

        return PageResponse.from(attendanceRepository.findAll(spec, sorted).map(this::toSummaryDto));
    }

    @Transactional(readOnly = true)
    public PageResponse<AttendancePunchDto> listPunches(UUID employeeId, Pageable pageable) {
        UUID companyId = tenantGuard.requireCompanyId();
        if (employeeId != null) {
            return PageResponse.from(punchRepository.findByCompanyIdAndEmployeeIdOrderByServerTimestampDesc(companyId, employeeId, pageable)
                .map(this::toPunchDto));
        }
        return PageResponse.from(punchRepository.findByCompanyIdOrderByServerTimestampDesc(companyId, pageable)
            .map(this::toPunchDto));
    }

    @Transactional(readOnly = true)
    public PageResponse<AttendanceExceptionDto> listExceptions(String status, Pageable pageable) {
        UUID companyId = tenantGuard.requireCompanyId();
        if (tenantGuard.hasRole("EMPLOYEE") && !tenantGuard.hasRole("COMPANY_ADMIN")
            && !tenantGuard.hasRole("HR_MANAGER") && !tenantGuard.hasRole("DEPARTMENT_MANAGER")) {
            return PageResponse.from(exceptionRepository.findByCompanyIdAndEmployeeIdOrderByCreatedAtDesc(
                companyId, tenantGuard.requireEmployeeId(), pageable).map(this::toExceptionDto));
        }
        if (status != null && !status.isBlank()) {
            return PageResponse.from(exceptionRepository.findByCompanyIdAndStatusOrderByCreatedAtDesc(companyId, status.toUpperCase(), pageable)
                .map(this::toExceptionDto));
        }
        return PageResponse.from(exceptionRepository.findByCompanyIdOrderByCreatedAtDesc(companyId, pageable)
            .map(this::toExceptionDto));
    }

    private AttendanceEntity resolveAttendanceRecordForPunch(UUID companyId, EmployeeEntity emp, String punchType, LocalDate today) {
        AttendanceEntity todayRec = attendanceRepository.findForUpdate(companyId, emp.getId(), today).orElse(null);
        if ("CHECK_IN".equals(punchType)) {
            return todayRec;
        }
        if (todayRec != null && !"NOT_CHECKED_IN".equals(todayRec.getCurrentPunchState())) {
            return todayRec;
        }
        // Check yesterday for active overnight shift
        Optional<AttendanceEntity> yesterdayRec = attendanceRepository.findForUpdate(companyId, emp.getId(), today.minusDays(1));
        if (yesterdayRec.isPresent() && ("CHECKED_IN".equals(yesterdayRec.get().getCurrentPunchState())
            || "ON_BREAK".equals(yesterdayRec.get().getCurrentPunchState()))) {
            return yesterdayRec.get();
        }
        return todayRec;
    }

    private void validatePunchSequence(AttendanceEntity att, String punchType) {
        String state = att != null ? att.getCurrentPunchState() : "NOT_CHECKED_IN";
        switch (punchType) {
            case "CHECK_IN" -> {
                if (!"NOT_CHECKED_IN".equals(state)) {
                    throw new BusinessRuleException(HttpStatus.CONFLICT, "DUPLICATE_PUNCH",
                        "You have already checked in for today's shift.");
                }
            }
            case "BREAK_START" -> {
                if (!"CHECKED_IN".equals(state)) {
                    throw new BusinessRuleException(HttpStatus.CONFLICT, "INVALID_PUNCH_SEQUENCE",
                        "You must be checked in before starting a break.");
                }
            }
            case "BREAK_END" -> {
                if (!"ON_BREAK".equals(state)) {
                    throw new BusinessRuleException(HttpStatus.CONFLICT, "INVALID_PUNCH_SEQUENCE",
                        "No active break to end.");
                }
            }
            case "CHECK_OUT" -> {
                if ("NOT_CHECKED_IN".equals(state)) {
                    throw new BusinessRuleException(HttpStatus.CONFLICT, "INVALID_PUNCH_SEQUENCE",
                        "You must check in before checking out.");
                }
                if ("ON_BREAK".equals(state)) {
                    throw new BusinessRuleException(HttpStatus.CONFLICT, "BREAK_ACTIVE",
                        "Please end your current break before checking out.");
                }
                if ("CHECKED_OUT".equals(state)) {
                    throw new BusinessRuleException(HttpStatus.CONFLICT, "DUPLICATE_PUNCH",
                        "You have already checked out for this shift.");
                }
            }
        }
    }

    private void recalculateAttendance(AttendanceEntity att, ShiftEntity shift, ZoneId zone) {
        List<AttendancePunchEntity> punches = punchRepository
            .findByCompanyIdAndAttendanceIdOrderByServerTimestampAsc(att.getCompanyId(), att.getId());

        Instant firstIn = null;
        Instant lastOut = null;
        Instant activeBreakStart = null;
        int breakMinutes = 0;

        for (AttendancePunchEntity p : punches) {
            if ("REJECTED".equals(p.getApprovalStatus())) continue;
            Instant ts = p.isOfflineSync() && p.getClientCapturedAt() != null ? p.getClientCapturedAt() : p.getServerTimestamp();
            switch (p.getPunchType()) {
                case "CHECK_IN" -> {
                    if (firstIn == null || ts.isBefore(firstIn)) firstIn = ts;
                }
                case "BREAK_START" -> activeBreakStart = ts;
                case "BREAK_END" -> {
                    if (activeBreakStart != null && ts.isAfter(activeBreakStart)) {
                        breakMinutes += (int) Duration.between(activeBreakStart, ts).toMinutes();
                        activeBreakStart = null;
                    }
                }
                case "CHECK_OUT" -> {
                    if (lastOut == null || ts.isAfter(lastOut)) lastOut = ts;
                }
            }
        }

        att.setFirstCheckInAt(firstIn);
        att.setLastCheckOutAt(lastOut);
        att.setTotalBreakMinutes(breakMinutes);

        int workMinutes = 0;
        if (firstIn != null && lastOut != null && lastOut.isAfter(firstIn)) {
            int gross = (int) Duration.between(firstIn, lastOut).toMinutes();
            workMinutes = Math.max(0, gross - breakMinutes);
        }
        att.setTotalWorkMinutes(workMinutes);

        int lateMin = 0;
        int earlyMin = 0;
        int overtimeMin = 0;
        String status = "PRESENT";

        if (shift != null && firstIn != null) {
            ZonedDateTime shiftStart = ZonedDateTime.of(att.getAttendanceDate(), shift.getStartTime(), zone);
            ZonedDateTime shiftEnd = shift.isOvernight() || !shift.getEndTime().isAfter(shift.getStartTime())
                ? ZonedDateTime.of(att.getAttendanceDate().plusDays(1), shift.getEndTime(), zone)
                : ZonedDateTime.of(att.getAttendanceDate(), shift.getEndTime(), zone);

            long delayAfterStart = Duration.between(shiftStart, firstIn.atZone(zone)).toMinutes();
            if (delayAfterStart > shift.getGracePeriodMinutes()) {
                lateMin = (int) delayAfterStart;
                status = "LATE";
            }
            if (lastOut != null) {
                long leftEarly = Duration.between(lastOut.atZone(zone), shiftEnd).toMinutes();
                if (leftEarly > 0) earlyMin = (int) leftEarly;

                if (workMinutes < shift.getHalfDayThresholdMinutes()) {
                    status = "HALF_DAY";
                } else if (shift.isOvertimeEnabled()
                    && workMinutes > shift.getFullDayThresholdMinutes() + shift.getOvertimeThresholdMinutes()) {
                    overtimeMin = workMinutes - shift.getFullDayThresholdMinutes();
                }
            }
        }

        att.setLateMinutes(lateMin);
        att.setEarlyDepartureMinutes(earlyMin);
        att.setOvertimeMinutes(overtimeMin);
        if (!"UNDER_REVIEW".equals(att.getStatus()) && !"REJECTED".equals(att.getStatus())) {
            att.setStatus(status);
        }
    }

    private UUID validateDeviceIfPresent(UUID companyId, UUID employeeId, String deviceIdentifier) {
        if (deviceIdentifier == null || deviceIdentifier.isBlank()) {
            return null;
        }
        Optional<DeviceEntity> dev = deviceRepository.findByCompanyIdAndEmployeeIdAndDeviceIdentifier(
            companyId, employeeId, deviceIdentifier.trim()
        );
        if (dev.isPresent()) {
            if (dev.get().isRevoked()) {
                throw new BusinessRuleException(HttpStatus.FORBIDDEN, "DEVICE_REVOKED", "This device has been revoked.");
            }
            dev.get().setLastSeenAt(Instant.now());
            deviceRepository.save(dev.get());
            return dev.get().getId();
        }
        return null;
    }

    private PunchResponseDto buildExistingPunchResponse(AttendancePunchEntity p, UUID companyId) {
        AttendanceEntity att = p.getAttendanceId() != null
            ? attendanceRepository.findByIdAndCompanyId(p.getAttendanceId(), companyId).orElse(null)
            : null;
        CompanyEntity comp = companyRepository.findByIdAndDeletedAtIsNull(companyId).orElse(null);
        ZoneId zone = safeZone(comp != null ? comp.getTimezone() : "Asia/Kolkata");

        return new PunchResponseDto(
            p.getId(), p.getAttendanceId(), p.getPunchType(), p.getApprovalStatus(),
            att != null ? att.getCurrentPunchState() : "NOT_CHECKED_IN",
            p.getServerTimestamp(), p.getServerTimestamp().atZone(zone).format(LOCAL_TS_FMT),
            p.isFaceVerified(), p.getFaceConfidence() != null ? p.getFaceConfidence().doubleValue() : null,
            p.isLivenessPassed(), p.isGeofencePassed(),
            p.getDistanceFromGeofenceMeters() != null ? p.getDistanceFromGeofenceMeters().doubleValue() : null,
            "UNDER_REVIEW".equals(p.getApprovalStatus()),
            "Duplicate request matched existing punch record."
        );
    }

    private void recordCorrection(UUID companyId, AttendanceEntity att, String field, String oldVal, String newVal, String reason, UUID actor) {
        AttendanceCorrectionEntity c = new AttendanceCorrectionEntity();
        c.setCompanyId(companyId);
        c.setAttendanceId(att.getId());
        c.setEmployeeId(att.getEmployeeId());
        c.setFieldName(field);
        c.setOriginalValue(oldVal);
        c.setUpdatedValue(newVal);
        c.setReason(reason);
        c.setCorrectedBy(actor);
        correctionRepository.save(c);
    }

    public static ZoneId safeZone(String timezone) {
        try {
            return timezone != null && !timezone.isBlank() ? ZoneId.of(timezone) : ZoneId.of("Asia/Kolkata");
        } catch (Exception ex) {
            return ZoneId.of("Asia/Kolkata");
        }
    }

    public AttendanceSummaryDto toSummaryDto(AttendanceEntity a) {
        EmployeeEntity emp = employeeRepository.findByIdAndCompanyIdAndDeletedAtIsNull(a.getEmployeeId(), a.getCompanyId()).orElse(null);
        String branchName = emp != null && emp.getBranchId() != null
            ? branchRepository.findByIdAndCompanyIdAndDeletedAtIsNull(emp.getBranchId(), a.getCompanyId()).map(BranchEntity::getName).orElse(null)
            : null;
        String deptName = emp != null && emp.getDepartmentId() != null
            ? departmentRepository.findByIdAndCompanyIdAndDeletedAtIsNull(emp.getDepartmentId(), a.getCompanyId()).map(DepartmentEntity::getName).orElse(null)
            : null;

        return new AttendanceSummaryDto(
            a.getId(), a.getEmployeeId(), emp != null ? emp.getEmployeeCode() : null,
            emp != null ? emp.getFullName() : "Unknown", branchName, deptName,
            a.getAttendanceDate(), a.getStatus(), a.getCurrentPunchState(),
            a.getFirstCheckInAt(), a.getLastCheckOutAt(), a.getTotalWorkMinutes(),
            a.getTotalBreakMinutes(), a.getLateMinutes(), a.getEarlyDepartureMinutes(),
            a.getOvertimeMinutes(), a.isManualCorrected(), a.getCorrectionReason()
        );
    }

    private AttendancePunchDto toPunchDto(AttendancePunchEntity p) {
        String empName = employeeRepository.findByIdAndCompanyIdAndDeletedAtIsNull(p.getEmployeeId(), p.getCompanyId())
            .map(EmployeeEntity::getFullName).orElse("Unknown");
        return new AttendancePunchDto(
            p.getId(), p.getEmployeeId(), empName, p.getPunchType(), p.getServerTimestamp(),
            p.getClientCapturedAt(), p.isOfflineSync(), p.getOfflineDelaySeconds(),
            p.getVerificationMethod(), p.isFaceVerified(), p.getFaceConfidence(), p.isLivenessPassed(),
            p.getLatitude(), p.getLongitude(), p.getGpsAccuracyMeters(), p.getDistanceFromGeofenceMeters(),
            p.isGeofencePassed(), p.isMockLocationDetected(), p.getSuspiciousFlags(),
            p.getApprovalStatus(), p.getRejectionReason()
        );
    }

    private AttendanceExceptionDto toExceptionDto(AttendanceExceptionEntity e) {
        EmployeeEntity emp = employeeRepository.findByIdAndCompanyIdAndDeletedAtIsNull(e.getEmployeeId(), e.getCompanyId()).orElse(null);
        return new AttendanceExceptionDto(
            e.getId(), e.getEmployeeId(), emp != null ? emp.getFullName() : "Unknown",
            emp != null ? emp.getEmployeeCode() : null, e.getAttendanceId(), e.getPunchId(),
            e.getExceptionType(), e.getRequestedPunchType(), e.getRequestedTimestamp(),
            e.getReason(), e.getEvidenceMetadata(), e.getStatus(), e.getReviewedBy(),
            e.getReviewedAt(), e.getReviewerRemarks(), e.getCreatedAt()
        );
    }
}
