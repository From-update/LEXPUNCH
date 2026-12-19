package com.lexiontech.lexpunch.controller;

import com.lexiontech.lexpunch.common.ApiResponse;
import com.lexiontech.lexpunch.common.PageResponse;
import com.lexiontech.lexpunch.domain.HolidayEntity;
import com.lexiontech.lexpunch.dto.AttendanceDtos.*;
import com.lexiontech.lexpunch.service.ShiftGeofenceService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "Shifts, Geofences & Holidays", description = "Shift configuration, branch geofences, and company holidays")
public class ShiftGeofenceController {

    private final ShiftGeofenceService service;

    public ShiftGeofenceController(ShiftGeofenceService service) {
        this.service = service;
    }

    @GetMapping("/shifts")
    @PreAuthorize("hasAuthority('PERM_SHIFT_READ')")
    public ApiResponse<PageResponse<ShiftDto>> listShifts(
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "50") int size
    ) {
        return ApiResponse.ok(service.listShifts(PageRequest.of(page, size)));
    }

    @PostMapping("/shifts")
    @PreAuthorize("hasAuthority('PERM_SHIFT_WRITE')")
    public ApiResponse<ShiftDto> createShift(@Valid @RequestBody ShiftRequest req) {
        return ApiResponse.ok("Shift created", service.createShift(req));
    }

    @PutMapping("/shifts/{id}")
    @PreAuthorize("hasAuthority('PERM_SHIFT_WRITE')")
    public ApiResponse<ShiftDto> updateShift(@PathVariable UUID id, @Valid @RequestBody ShiftRequest req) {
        return ApiResponse.ok("Shift updated", service.updateShift(id, req));
    }

    @PostMapping("/shifts/assign")
    @PreAuthorize("hasAuthority('PERM_SHIFT_WRITE')")
    public ApiResponse<Void> assignShift(@Valid @RequestBody AssignShiftRequest req) {
        service.assignShift(req);
        return ApiResponse.ok("Shift assigned to employee", null);
    }

    @GetMapping("/geofences")
    @PreAuthorize("hasAuthority('PERM_GEOFENCE_READ')")
    public ApiResponse<PageResponse<GeofenceDto>> listGeofences(
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "50") int size
    ) {
        return ApiResponse.ok(service.listGeofences(PageRequest.of(page, size)));
    }

    @PostMapping("/geofences")
    @PreAuthorize("hasAuthority('PERM_GEOFENCE_WRITE')")
    public ApiResponse<GeofenceDto> createGeofence(@Valid @RequestBody GeofenceRequest req) {
        return ApiResponse.ok("Geofence created", service.createGeofence(req));
    }

    @PutMapping("/geofences/{id}")
    @PreAuthorize("hasAuthority('PERM_GEOFENCE_WRITE')")
    public ApiResponse<GeofenceDto> updateGeofence(@PathVariable UUID id, @Valid @RequestBody GeofenceRequest req) {
        return ApiResponse.ok("Geofence updated", service.updateGeofence(id, req));
    }

    @DeleteMapping("/geofences/{id}")
    @PreAuthorize("hasAuthority('PERM_GEOFENCE_WRITE')")
    public ApiResponse<Void> deleteGeofence(@PathVariable UUID id) {
        service.deleteGeofence(id);
        return ApiResponse.ok("Geofence deleted", null);
    }

    @GetMapping("/holidays")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<List<HolidayEntity>> listHolidays() {
        return ApiResponse.ok(service.listHolidays());
    }

    @PostMapping("/holidays")
    @PreAuthorize("hasAnyAuthority('PERM_COMPANY_SETTINGS_MANAGE','PERM_SHIFT_WRITE')")
    public ApiResponse<HolidayEntity> createHoliday(@Valid @RequestBody HolidayRequest req) {
        return ApiResponse.ok("Holiday added", service.createHoliday(req));
    }

    @DeleteMapping("/holidays/{id}")
    @PreAuthorize("hasAnyAuthority('PERM_COMPANY_SETTINGS_MANAGE','PERM_SHIFT_WRITE')")
    public ApiResponse<Void> deleteHoliday(@PathVariable UUID id) {
        service.deleteHoliday(id);
        return ApiResponse.ok("Holiday deleted", null);
    }
}
