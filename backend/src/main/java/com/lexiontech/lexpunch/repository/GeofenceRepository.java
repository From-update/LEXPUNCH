package com.lexiontech.lexpunch.repository;

import com.lexiontech.lexpunch.domain.GeofenceEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface GeofenceRepository extends JpaRepository<GeofenceEntity, UUID> {
    Page<GeofenceEntity> findByCompanyIdAndDeletedAtIsNull(UUID companyId, Pageable pageable);
    List<GeofenceEntity> findByCompanyIdAndActiveTrueAndDeletedAtIsNull(UUID companyId);
    List<GeofenceEntity> findByCompanyIdAndBranchIdAndActiveTrueAndDeletedAtIsNull(UUID companyId, UUID branchId);
    Optional<GeofenceEntity> findByIdAndCompanyIdAndDeletedAtIsNull(UUID id, UUID companyId);
}
