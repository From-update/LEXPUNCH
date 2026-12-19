package com.lexiontech.lexpunch.repository;

import com.lexiontech.lexpunch.domain.AttendanceExceptionEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface AttendanceExceptionRepository extends JpaRepository<AttendanceExceptionEntity, UUID> {
    Optional<AttendanceExceptionEntity> findByIdAndCompanyId(UUID id, UUID companyId);
    Page<AttendanceExceptionEntity> findByCompanyIdOrderByCreatedAtDesc(UUID companyId, Pageable pageable);
    Page<AttendanceExceptionEntity> findByCompanyIdAndStatusOrderByCreatedAtDesc(UUID companyId, String status, Pageable pageable);
    Page<AttendanceExceptionEntity> findByCompanyIdAndEmployeeIdOrderByCreatedAtDesc(UUID companyId, UUID employeeId, Pageable pageable);
}
