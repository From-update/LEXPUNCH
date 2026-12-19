package com.lexiontech.lexpunch.controller;

import com.lexiontech.lexpunch.common.ApiResponse;
import com.lexiontech.lexpunch.common.ResourceNotFoundException;
import com.lexiontech.lexpunch.domain.EmployeeEntity;
import com.lexiontech.lexpunch.dto.BiometricDtos.CompanyMediaStatsDto;
import com.lexiontech.lexpunch.dto.BiometricDtos.MediaCaptureItemDto;
import com.lexiontech.lexpunch.repository.EmployeeRepository;
import com.lexiontech.lexpunch.security.TenantGuard;
import com.lexiontech.lexpunch.service.MediaArchiveService;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "Media Archive", description = "Tenant-scoped compressed WebP biometric capture archive")
public class MediaController {

    private final MediaArchiveService mediaArchiveService;
    private final EmployeeRepository employeeRepository;
    private final TenantGuard tenantGuard;

    public MediaController(
        MediaArchiveService mediaArchiveService,
        EmployeeRepository employeeRepository,
        TenantGuard tenantGuard
    ) {
        this.mediaArchiveService = mediaArchiveService;
        this.employeeRepository = employeeRepository;
        this.tenantGuard = tenantGuard;
    }

    @GetMapping("/employees/{id}/photo")
    @PreAuthorize("hasAuthority('PERM_EMPLOYEE_READ') or hasAuthority('PERM_ATTENDANCE_PUNCH')")
    public ResponseEntity<byte[]> getEmployeePhoto(@PathVariable UUID id) {
        UUID companyId = tenantGuard.requireCompanyId();
        EmployeeEntity emp = employeeRepository.findByIdAndCompanyIdAndDeletedAtIsNull(id, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Employee not found."));
        String key = emp.getPhotoMediaPath();
        if (key == null || key.isBlank()) {
            throw new ResourceNotFoundException("No enrolled face photo stored for this employee.");
        }
        byte[] bytes = mediaArchiveService.readCompanyMediaFile(companyId, key);
        MediaType contentType = MediaType.parseMediaType(key.endsWith(".webp") ? "image/webp" : "image/jpeg");
        return ResponseEntity.ok()
            .cacheControl(CacheControl.maxAge(300, TimeUnit.SECONDS).cachePrivate())
            .contentType(contentType)
            .body(bytes);
    }

    @GetMapping("/employees/{id}/media")
    @PreAuthorize("hasAuthority('PERM_EMPLOYEE_READ')")
    public ApiResponse<List<MediaCaptureItemDto>> listEmployeeMedia(@PathVariable UUID id) {
        UUID companyId = tenantGuard.requireCompanyId();
        return ApiResponse.ok(mediaArchiveService.listEmployeeMedia(companyId, id));
    }

    @GetMapping("/media/stats")
    @PreAuthorize("hasAuthority('PERM_EMPLOYEE_READ')")
    public ApiResponse<CompanyMediaStatsDto> getCompanyMediaStats() {
        UUID companyId = tenantGuard.requireCompanyId();
        return ApiResponse.ok(mediaArchiveService.getCompanyStats(companyId));
    }

    @GetMapping("/media/file")
    @PreAuthorize("hasAuthority('PERM_EMPLOYEE_READ')")
    public ResponseEntity<byte[]> readMediaFile(@RequestParam String key) {
        UUID companyId = tenantGuard.requireCompanyId();
        byte[] bytes = mediaArchiveService.readCompanyMediaFile(companyId, key);
        MediaType contentType = MediaType.parseMediaType(key.endsWith(".webp") ? "image/webp" : "image/jpeg");
        return ResponseEntity.ok()
            .cacheControl(CacheControl.maxAge(300, TimeUnit.SECONDS).cachePrivate())
            .contentType(contentType)
            .body(bytes);
    }
}
