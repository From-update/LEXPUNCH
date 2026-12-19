package com.lexiontech.lexpunch.repository;

import com.lexiontech.lexpunch.domain.EmployeeShiftEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface EmployeeShiftRepository extends JpaRepository<EmployeeShiftEntity, UUID> {

    @Query("""
        SELECT es FROM EmployeeShiftEntity es
        WHERE es.companyId = :companyId
          AND es.employeeId = :employeeId
          AND es.effectiveFrom <= :onDate
          AND (es.effectiveTo IS NULL OR es.effectiveTo >= :onDate)
        ORDER BY es.primary DESC, es.effectiveFrom DESC
        """)
    List<EmployeeShiftEntity> findActiveAssignments(
        @Param("companyId") UUID companyId,
        @Param("employeeId") UUID employeeId,
        @Param("onDate") LocalDate onDate
    );

    default Optional<EmployeeShiftEntity> findPrimaryShiftForDate(UUID companyId, UUID employeeId, LocalDate onDate) {
        return findActiveAssignments(companyId, employeeId, onDate).stream().findFirst();
    }
}
