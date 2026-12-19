package com.lexiontech.lexpunch.repository;

import com.lexiontech.lexpunch.domain.BranchEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface BranchRepository extends JpaRepository<BranchEntity, UUID> {
    Page<BranchEntity> findByCompanyIdAndDeletedAtIsNull(UUID companyId, Pageable pageable);
    List<BranchEntity> findByCompanyIdAndDeletedAtIsNullOrderByNameAsc(UUID companyId);
    Optional<BranchEntity> findByIdAndCompanyIdAndDeletedAtIsNull(UUID id, UUID companyId);
    boolean existsByCompanyIdAndCodeAndDeletedAtIsNull(UUID companyId, String code);
}
