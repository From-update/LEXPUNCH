package com.lexiontech.lexpunch.repository;

import com.lexiontech.lexpunch.domain.CompanyEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface CompanyRepository extends JpaRepository<CompanyEntity, UUID> {
    Page<CompanyEntity> findByDeletedAtIsNull(Pageable pageable);
    Optional<CompanyEntity> findByIdAndDeletedAtIsNull(UUID id);
    Optional<CompanyEntity> findBySlugAndDeletedAtIsNull(String slug);
    boolean existsBySlug(String slug);
}
