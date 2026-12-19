package com.lexiontech.lexpunch.service;

import com.lexiontech.lexpunch.common.BusinessRuleException;
import com.lexiontech.lexpunch.common.PageResponse;
import com.lexiontech.lexpunch.common.ResourceNotFoundException;
import com.lexiontech.lexpunch.domain.*;
import com.lexiontech.lexpunch.dto.AttendanceDtos.*;
import com.lexiontech.lexpunch.repository.*;
import com.lexiontech.lexpunch.security.TenantContext;
import com.lexiontech.lexpunch.security.TenantGuard;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.*;

@Service
public class ShiftGeofenceService {

    private static final double EARTH_RADIUS_METERS = 6_371_000.0;

    private final GeofenceRepository geofenceRepository;
    private final BranchRepository branchRepository;
    private final ShiftRepository shiftRepository;
    private final EmployeeShiftRepository employeeShiftRepository;
    private final EmployeeRepository employeeRepository;
    private final HolidayRepository holidayRepository;
    private final TenantGuard tenantGuard;
    private final AuditService auditService;

    public ShiftGeofenceService(
        GeofenceRepository geofenceRepository,
        BranchRepository branchRepository,
        ShiftRepository shiftRepository,
        EmployeeShiftRepository employeeShiftRepository,
        EmployeeRepository employeeRepository,
        HolidayRepository holidayRepository,
        TenantGuard tenantGuard,
        AuditService auditService
    ) {
        this.geofenceRepository = geofenceRepository;
        this.branchRepository = branchRepository;
        this.shiftRepository = shiftRepository;
        this.employeeShiftRepository = employeeShiftRepository;
        this.employeeRepository = employeeRepository;
        this.holidayRepository = holidayRepository;
        this.tenantGuard = tenantGuard;
        this.auditService = auditService;
    }

    // --- Geofences ---

    @Transactional(readOnly = true)
    public PageResponse<GeofenceDto> listGeofences(Pageable pageable) {
        UUID companyId = tenantGuard.requireCompanyId();
        return PageResponse.from(geofenceRepository.findByCompanyIdAndDeletedAtIsNull(companyId, pageable).map(this::toGeofenceDto));
    }

    @Transactional
    public GeofenceDto createGeofence(GeofenceRequest req) {
        UUID companyId = tenantGuard.requireCompanyId();
        branchRepository.findByIdAndCompanyIdAndDeletedAtIsNull(req.branchId(), companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Branch not found in company."));
        GeofenceEntity g = new GeofenceEntity();
        g.setCompanyId(companyId);
        applyGeofence(g, req);
        g = geofenceRepository.save(g);
        auditService.record(companyId, "GEOFENCE_CREATED", "GEOFENCE", g.getId(), null, Map.of("name", g.getName(), "radiusMeters", g.getRadiusMeters()), null);
        return toGeofenceDto(g);
    }

    @Transactional
    public GeofenceDto updateGeofence(UUID id, GeofenceRequest req) {
        UUID companyId = tenantGuard.requireCompanyId();
        GeofenceEntity g = geofenceRepository.findByIdAndCompanyIdAndDeletedAtIsNull(id, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Geofence not found."));
        branchRepository.findByIdAndCompanyIdAndDeletedAtIsNull(req.branchId(), companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Branch not found in company."));
        applyGeofence(g, req);
        g = geofenceRepository.save(g);
        auditService.record(companyId, "GEOFENCE_UPDATED", "GEOFENCE", g.getId(), null, Map.of("name", g.getName(), "radiusMeters", g.getRadiusMeters()), null);
        return toGeofenceDto(g);
    }

    @Transactional
    public void deleteGeofence(UUID id) {
        UUID companyId = tenantGuard.requireCompanyId();
        GeofenceEntity g = geofenceRepository.findByIdAndCompanyIdAndDeletedAtIsNull(id, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Geofence not found."));
        g.setActive(false);
        g.setDeletedAt(Instant.now());
        geofenceRepository.save(g);
    }

    public record GeofenceCheckResult(
        boolean passed,
        boolean accuracyAcceptable,
        double nearestDistanceMeters,
        GeofenceEntity matchedGeofence
    ) {}

    @Transactional(readOnly = true)
    public GeofenceCheckResult evaluateLocation(UUID companyId, UUID branchId, double lat, double lng, double accuracyMeters) {
        List<GeofenceEntity> candidates = branchId != null
            ? geofenceRepository.findByCompanyIdAndBranchIdAndActiveTrueAndDeletedAtIsNull(companyId, branchId)
            : List.of();
        if (candidates.isEmpty()) {
            candidates = geofenceRepository.findByCompanyIdAndActiveTrueAndDeletedAtIsNull(companyId);
        }
        if (candidates.isEmpty()) {
            // No geofences configured yet for company/branch
            return new GeofenceCheckResult(true, accuracyMeters <= 150.0, 0.0, null);
        }

        GeofenceEntity nearest = null;
        double minDistance = Double.MAX_VALUE;
        for (GeofenceEntity g : candidates) {
            double dist = haversineMeters(lat, lng, g.getLatitude().doubleValue(), g.getLongitude().doubleValue());
            if (dist < minDistance) {
                minDistance = dist;
                nearest = g;
            }
        }

        boolean accuracyOk = nearest != null && accuracyMeters <= nearest.getMaxAccuracyMeters();
        boolean insideRadius = nearest != null && minDistance <= nearest.getRadiusMeters();
        return new GeofenceCheckResult(insideRadius, accuracyOk, Math.round(minDistance * 100.0) / 100.0, nearest);
    }

    public static double haversineMeters(double lat1, double lon1, double lat2, double lon2) {
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
            + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
            * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        double c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
        return EARTH_RADIUS_METERS * c;
    }

    // --- Shifts ---

    @Transactional(readOnly = true)
    public PageResponse<ShiftDto> listShifts(Pageable pageable) {
        UUID companyId = tenantGuard.requireCompanyId();
        return PageResponse.from(shiftRepository.findByCompanyIdAndDeletedAtIsNull(companyId, pageable).map(this::toShiftDto));
    }

    @Transactional
    public ShiftDto createShift(ShiftRequest req) {
        UUID companyId = tenantGuard.requireCompanyId();
        if (req.branchId() != null) {
            branchRepository.findByIdAndCompanyIdAndDeletedAtIsNull(req.branchId(), companyId)
                .orElseThrow(() -> new ResourceNotFoundException("Branch not found in company."));
        }
        ShiftEntity s = new ShiftEntity();
        s.setCompanyId(companyId);
        applyShift(s, req);
        s = shiftRepository.save(s);
        auditService.record(companyId, "SHIFT_CREATED", "SHIFT", s.getId(), null, Map.of("name", s.getName(), "type", s.getShiftType()), null);
        return toShiftDto(s);
    }

    @Transactional
    public ShiftDto updateShift(UUID id, ShiftRequest req) {
        UUID companyId = tenantGuard.requireCompanyId();
        ShiftEntity s = shiftRepository.findByIdAndCompanyIdAndDeletedAtIsNull(id, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Shift not found."));
        applyShift(s, req);
        s = shiftRepository.save(s);
        auditService.record(companyId, "SHIFT_UPDATED", "SHIFT", s.getId(), null, Map.of("name", s.getName()), null);
        return toShiftDto(s);
    }

    @Transactional
    public void assignShift(AssignShiftRequest req) {
        UUID companyId = tenantGuard.requireCompanyId();
        employeeRepository.findByIdAndCompanyIdAndDeletedAtIsNull(req.employeeId(), companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Employee not found in company."));
        shiftRepository.findByIdAndCompanyIdAndDeletedAtIsNull(req.shiftId(), companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Shift not found in company."));

        EmployeeShiftEntity es = new EmployeeShiftEntity();
        es.setCompanyId(companyId);
        es.setEmployeeId(req.employeeId());
        es.setShiftId(req.shiftId());
        es.setEffectiveFrom(req.effectiveFrom());
        es.setEffectiveTo(req.effectiveTo());
        es.setPrimary(req.primary());
        es.setAssignedBy(TenantContext.getUserId());
        employeeShiftRepository.save(es);

        auditService.record(companyId, "SHIFT_ASSIGNED", "EMPLOYEE_SHIFT", es.getId(), null,
            Map.of("employeeId", req.employeeId().toString(), "shiftId", req.shiftId().toString()), null);
    }

    @Transactional(readOnly = true)
    public ShiftEntity resolveEmployeeShift(UUID companyId, EmployeeEntity employee, LocalDate onDate) {
        Optional<EmployeeShiftEntity> assigned = employeeShiftRepository.findPrimaryShiftForDate(companyId, employee.getId(), onDate);
        if (assigned.isPresent()) {
            Optional<ShiftEntity> shift = shiftRepository.findByIdAndCompanyIdAndDeletedAtIsNull(assigned.get().getShiftId(), companyId);
            if (shift.isPresent() && shift.get().isActive()) {
                return shift.get();
            }
        }
        List<ShiftEntity> companyShifts = shiftRepository.findByCompanyIdAndActiveTrueAndDeletedAtIsNull(companyId);
        if (employee.getBranchId() != null) {
            for (ShiftEntity s : companyShifts) {
                if (employee.getBranchId().equals(s.getBranchId())) {
                    return s;
                }
            }
        }
        return companyShifts.stream().findFirst().orElse(null);
    }

    // --- Holidays ---

    @Transactional(readOnly = true)
    public List<HolidayEntity> listHolidays() {
        return holidayRepository.findByCompanyIdOrderByHolidayDateAsc(tenantGuard.requireCompanyId());
    }

    @Transactional
    public HolidayEntity createHoliday(HolidayRequest req) {
        UUID companyId = tenantGuard.requireCompanyId();
        if (req.branchId() != null) {
            branchRepository.findByIdAndCompanyIdAndDeletedAtIsNull(req.branchId(), companyId)
                .orElseThrow(() -> new ResourceNotFoundException("Branch not found."));
        }
        HolidayEntity h = new HolidayEntity();
        h.setCompanyId(companyId);
        h.setBranchId(req.branchId());
        h.setName(req.name().trim());
        h.setHolidayDate(req.holidayDate());
        h.setOptional(req.optional());
        return holidayRepository.save(h);
    }

    @Transactional
    public void deleteHoliday(UUID id) {
        UUID companyId = tenantGuard.requireCompanyId();
        HolidayEntity h = holidayRepository.findByIdAndCompanyId(id, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Holiday not found."));
        holidayRepository.delete(h);
    }

    private void applyGeofence(GeofenceEntity g, GeofenceRequest req) {
        g.setBranchId(req.branchId());
        g.setName(req.name().trim());
        g.setLatitude(req.latitude());
        g.setLongitude(req.longitude());
        g.setRadiusMeters(req.radiusMeters());
        g.setMaxAccuracyMeters(req.maxAccuracyMeters());
        g.setStrictEnforcement(req.strictEnforcement());
        g.setAllowExceptionRequest(req.allowExceptionRequest());
        g.setActive(req.active());
    }

    private void applyShift(ShiftEntity s, ShiftRequest req) {
        String type = req.shiftType().trim().toUpperCase();
        if (!List.of("GENERAL", "MORNING", "EVENING", "NIGHT", "CUSTOM").contains(type)) {
            throw new BusinessRuleException("INVALID_SHIFT_TYPE", "Unsupported shift type: " + req.shiftType());
        }
        s.setBranchId(req.branchId());
        s.setName(req.name().trim());
        s.setShiftType(type);
        s.setStartTime(req.startTime());
        s.setEndTime(req.endTime());
        boolean overnight = req.overnight() || !req.endTime().isAfter(req.startTime());
        s.setOvernight(overnight);
        s.setGracePeriodMinutes(req.gracePeriodMinutes());
        s.setHalfDayThresholdMinutes(req.halfDayThresholdMinutes());
        s.setFullDayThresholdMinutes(req.fullDayThresholdMinutes());
        s.setBreakDurationMinutes(req.breakDurationMinutes());
        s.setOvertimeEnabled(req.overtimeEnabled());
        s.setOvertimeThresholdMinutes(req.overtimeThresholdMinutes());
        s.setWeeklyOffDays(req.weeklyOffDays().toUpperCase());
        s.setEffectiveFrom(req.effectiveFrom());
        s.setEffectiveTo(req.effectiveTo());
        s.setActive(req.active());
    }

    public GeofenceDto toGeofenceDto(GeofenceEntity g) {
        String branchName = branchRepository.findByIdAndCompanyIdAndDeletedAtIsNull(g.getBranchId(), g.getCompanyId())
            .map(BranchEntity::getName).orElse(null);
        return new GeofenceDto(
            g.getId(), g.getCompanyId(), g.getBranchId(), branchName, g.getName(),
            g.getLatitude(), g.getLongitude(), g.getRadiusMeters(), g.getMaxAccuracyMeters(),
            g.isStrictEnforcement(), g.isAllowExceptionRequest(), g.isActive()
        );
    }

    public ShiftDto toShiftDto(ShiftEntity s) {
        return new ShiftDto(
            s.getId(), s.getCompanyId(), s.getBranchId(), s.getName(), s.getShiftType(),
            s.getStartTime(), s.getEndTime(), s.isOvernight(), s.getGracePeriodMinutes(),
            s.getHalfDayThresholdMinutes(), s.getFullDayThresholdMinutes(), s.getBreakDurationMinutes(),
            s.isOvertimeEnabled(), s.getOvertimeThresholdMinutes(), s.getWeeklyOffDays(),
            s.getEffectiveFrom(), s.getEffectiveTo(), s.isActive()
        );
    }
}
