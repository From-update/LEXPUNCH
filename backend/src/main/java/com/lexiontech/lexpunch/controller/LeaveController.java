package com.lexiontech.lexpunch.controller;

import com.lexiontech.lexpunch.common.ApiResponse;
import com.lexiontech.lexpunch.common.PageResponse;
import com.lexiontech.lexpunch.dto.LeaveDtos.*;
import com.lexiontech.lexpunch.service.LeaveService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "Leaves", description = "Leave types, employee leave applications, document uploads, and manager approvals")
public class LeaveController {

    private final LeaveService leaveService;

    public LeaveController(LeaveService leaveService) {
        this.leaveService = leaveService;
    }

    @GetMapping("/leave-types")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<List<LeaveTypeDto>> listLeaveTypes() {
        return ApiResponse.ok(leaveService.listLeaveTypes());
    }

    @PostMapping("/leave-types")
    @PreAuthorize("hasAuthority('PERM_LEAVE_TYPE_WRITE')")
    public ApiResponse<LeaveTypeDto> createLeaveType(@Valid @RequestBody LeaveTypeRequest req) {
        return ApiResponse.ok("Leave type created", leaveService.createLeaveType(req));
    }

    @PutMapping("/leave-types/{id}")
    @PreAuthorize("hasAuthority('PERM_LEAVE_TYPE_WRITE')")
    public ApiResponse<LeaveTypeDto> updateLeaveType(@PathVariable UUID id, @Valid @RequestBody LeaveTypeRequest req) {
        return ApiResponse.ok("Leave type updated", leaveService.updateLeaveType(id, req));
    }

    @PostMapping(value = "/leaves", consumes = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("hasAuthority('PERM_LEAVE_APPLY')")
    public ApiResponse<LeaveRequestDto> applyLeaveJson(@Valid @RequestBody CreateLeaveRequest req) {
        return ApiResponse.ok("Leave request submitted", leaveService.applyLeave(req, null));
    }

    @PostMapping(value = "/leaves", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAuthority('PERM_LEAVE_APPLY')")
    public ApiResponse<LeaveRequestDto> applyLeaveMultipart(
        @Valid @RequestPart("payload") CreateLeaveRequest req,
        @RequestPart(value = "document", required = false) MultipartFile document
    ) {
        return ApiResponse.ok("Leave request submitted", leaveService.applyLeave(req, document));
    }

    @GetMapping("/leaves")
    @PreAuthorize("hasAnyAuthority('PERM_LEAVE_APPLY','PERM_LEAVE_READ')")
    public ApiResponse<PageResponse<LeaveRequestDto>> listLeaves(
        @RequestParam(required = false) String status,
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "20") int size
    ) {
        return ApiResponse.ok(leaveService.listLeaves(status, PageRequest.of(page, size)));
    }

    @PatchMapping("/leaves/{id}/approve")
    @PreAuthorize("hasAuthority('PERM_LEAVE_APPROVE')")
    public ApiResponse<LeaveRequestDto> approveLeave(
        @PathVariable UUID id,
        @RequestBody(required = false) ReviewLeaveRequest req
    ) {
        return ApiResponse.ok("Leave approved", leaveService.approveLeave(id, req != null ? req.remarks() : null));
    }

    @PatchMapping("/leaves/{id}/reject")
    @PreAuthorize("hasAuthority('PERM_LEAVE_APPROVE')")
    public ApiResponse<LeaveRequestDto> rejectLeave(
        @PathVariable UUID id,
        @RequestBody(required = false) ReviewLeaveRequest req
    ) {
        return ApiResponse.ok("Leave rejected", leaveService.rejectLeave(id, req != null ? req.remarks() : null));
    }

    @PatchMapping("/leaves/{id}/cancel")
    @PreAuthorize("hasAuthority('PERM_LEAVE_APPLY')")
    public ApiResponse<LeaveRequestDto> cancelLeave(@PathVariable UUID id) {
        return ApiResponse.ok("Leave cancelled", leaveService.cancelLeave(id));
    }

    @GetMapping("/leaves/{id}/document")
    @PreAuthorize("hasAnyAuthority('PERM_LEAVE_APPLY','PERM_LEAVE_READ')")
    public ResponseEntity<byte[]> downloadDocument(@PathVariable UUID id) {
        byte[] bytes = leaveService.downloadLeaveDocument(id);
        return ResponseEntity.ok()
            .contentType(MediaType.APPLICATION_OCTET_STREAM)
            .body(bytes);
    }
}
