package com.lexiontech.lexpunch.repository;

import com.lexiontech.lexpunch.domain.ShiftEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ShiftRepository extends JpaRepository<ShiftEntity, UUID> {
    Page<ShiftEntity> findByCompanyIdAndDeletedAtIsNull(UUID companyId, Pageable pageable);
    List<ShiftEntity> findByCompanyIdAndActiveTrueAndDeletedAtIsNull(UUID companyId);
    Optional<ShiftEntity> findByIdAndCompanyIdAndDeletedAtIsNull(UUID id, UUID companyId);
}
