package com.lexiontech.lexpunch.repository;

import com.lexiontech.lexpunch.domain.LeaveTypeEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface LeaveTypeRepository extends JpaRepository<LeaveTypeEntity, UUID> {
    List<LeaveTypeEntity> findByCompanyIdAndActiveTrueOrderByNameAsc(UUID companyId);
    List<LeaveTypeEntity> findByCompanyIdOrderByNameAsc(UUID companyId);
    Optional<LeaveTypeEntity> findByIdAndCompanyId(UUID id, UUID companyId);
    boolean existsByCompanyIdAndCode(UUID companyId, String code);
}
