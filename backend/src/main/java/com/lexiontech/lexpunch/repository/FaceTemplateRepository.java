package com.lexiontech.lexpunch.repository;

import com.lexiontech.lexpunch.domain.FaceTemplateEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface FaceTemplateRepository extends JpaRepository<FaceTemplateEntity, UUID> {
    Optional<FaceTemplateEntity> findTopByCompanyIdAndEmployeeIdAndStatusOrderByCreatedAtDesc(
        UUID companyId, UUID employeeId, String status
    );
    List<FaceTemplateEntity> findByCompanyIdAndEmployeeIdAndStatus(UUID companyId, UUID employeeId, String status);
    Optional<FaceTemplateEntity> findByIdAndCompanyId(UUID id, UUID companyId);
}
