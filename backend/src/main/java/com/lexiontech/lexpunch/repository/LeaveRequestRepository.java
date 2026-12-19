package com.lexiontech.lexpunch.repository;

import com.lexiontech.lexpunch.domain.LeaveRequestEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface LeaveRequestRepository extends JpaRepository<LeaveRequestEntity, UUID> {
    Optional<LeaveRequestEntity> findByIdAndCompanyId(UUID id, UUID companyId);
    Page<LeaveRequestEntity> findByCompanyIdAndEmployeeIdOrderByCreatedAtDesc(UUID companyId, UUID employeeId, Pageable pageable);
    Page<LeaveRequestEntity> findByCompanyIdOrderByCreatedAtDesc(UUID companyId, Pageable pageable);
    Page<LeaveRequestEntity> findByCompanyIdAndStatusOrderByCreatedAtDesc(UUID companyId, String status, Pageable pageable);

    @Query("""
        SELECT lr FROM LeaveRequestEntity lr
        WHERE lr.companyId = :companyId
          AND lr.employeeId = :employeeId
          AND lr.status = 'APPROVED'
          AND lr.startDate <= :onDate
          AND lr.endDate >= :onDate
        """)
    List<LeaveRequestEntity> findApprovedLeavesOnDate(
        @Param("companyId") UUID companyId,
        @Param("employeeId") UUID employeeId,
        @Param("onDate") LocalDate onDate
    );

    @Query("""
        SELECT lr FROM LeaveRequestEntity lr
        WHERE lr.companyId = :companyId
          AND lr.status = 'APPROVED'
          AND lr.startDate <= :onDate
          AND lr.endDate >= :onDate
        """)
    List<LeaveRequestEntity> findCompanyApprovedLeavesOnDate(
        @Param("companyId") UUID companyId,
        @Param("onDate") LocalDate onDate
    );

    @Query("""
        SELECT lr FROM LeaveRequestEntity lr
        WHERE lr.companyId = :companyId
          AND lr.status = 'APPROVED'
          AND lr.startDate <= :endDate
          AND lr.endDate >= :startDate
        """)
    List<LeaveRequestEntity> findCompanyApprovedLeavesOverlapping(
        @Param("companyId") UUID companyId,
        @Param("startDate") LocalDate startDate,
        @Param("endDate") LocalDate endDate
    );
}
