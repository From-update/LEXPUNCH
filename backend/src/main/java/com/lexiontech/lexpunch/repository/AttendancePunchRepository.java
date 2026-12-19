package com.lexiontech.lexpunch.repository;

import com.lexiontech.lexpunch.domain.AttendancePunchEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AttendancePunchRepository extends JpaRepository<AttendancePunchEntity, UUID> {
    Optional<AttendancePunchEntity> findByCompanyIdAndIdempotencyKey(UUID companyId, String idempotencyKey);
    List<AttendancePunchEntity> findByCompanyIdAndAttendanceIdOrderByServerTimestampAsc(UUID companyId, UUID attendanceId);
    Page<AttendancePunchEntity> findByCompanyIdAndEmployeeIdOrderByServerTimestampDesc(UUID companyId, UUID employeeId, Pageable pageable);
    Page<AttendancePunchEntity> findByCompanyIdOrderByServerTimestampDesc(UUID companyId, Pageable pageable);
}
