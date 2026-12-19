package com.lexiontech.lexpunch.repository;

import com.lexiontech.lexpunch.domain.AttendanceEntity;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AttendanceRepository extends JpaRepository<AttendanceEntity, UUID>, JpaSpecificationExecutor<AttendanceEntity> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        SELECT a FROM AttendanceEntity a
        WHERE a.companyId = :companyId AND a.employeeId = :employeeId AND a.attendanceDate = :date
        """)
    Optional<AttendanceEntity> findForUpdate(
        @Param("companyId") UUID companyId,
        @Param("employeeId") UUID employeeId,
        @Param("date") LocalDate date
    );

    Optional<AttendanceEntity> findByCompanyIdAndEmployeeIdAndAttendanceDate(UUID companyId, UUID employeeId, LocalDate date);
    Optional<AttendanceEntity> findByIdAndCompanyId(UUID id, UUID companyId);
    List<AttendanceEntity> findByCompanyIdAndEmployeeIdAndAttendanceDateBetweenOrderByAttendanceDateDesc(
        UUID companyId, UUID employeeId, LocalDate start, LocalDate end
    );
    List<AttendanceEntity> findByCompanyIdAndAttendanceDateBetween(UUID companyId, LocalDate start, LocalDate end);
    List<AttendanceEntity> findByCompanyIdAndAttendanceDate(UUID companyId, LocalDate date);
}
