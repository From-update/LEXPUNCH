package com.lexiontech.lexpunch.repository;

import com.lexiontech.lexpunch.domain.DepartmentEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface DepartmentRepository extends JpaRepository<DepartmentEntity, UUID> {
    Page<DepartmentEntity> findByCompanyIdAndDeletedAtIsNull(UUID companyId, Pageable pageable);
    List<DepartmentEntity> findByCompanyIdAndDeletedAtIsNullOrderByNameAsc(UUID companyId);
    Optional<DepartmentEntity> findByIdAndCompanyIdAndDeletedAtIsNull(UUID id, UUID companyId);
    boolean existsByCompanyIdAndCodeAndDeletedAtIsNull(UUID companyId, String code);
}
