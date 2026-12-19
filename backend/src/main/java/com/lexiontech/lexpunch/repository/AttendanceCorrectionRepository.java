package com.lexiontech.lexpunch.repository;

import com.lexiontech.lexpunch.domain.AttendanceCorrectionEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface AttendanceCorrectionRepository extends JpaRepository<AttendanceCorrectionEntity, UUID> {
    List<AttendanceCorrectionEntity> findByCompanyIdAndAttendanceIdOrderByCorrectedAtDesc(UUID companyId, UUID attendanceId);
}
