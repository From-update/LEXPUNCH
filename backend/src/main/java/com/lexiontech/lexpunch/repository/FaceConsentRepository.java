package com.lexiontech.lexpunch.repository;

import com.lexiontech.lexpunch.domain.FaceConsentEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface FaceConsentRepository extends JpaRepository<FaceConsentEntity, UUID> {
    Optional<FaceConsentEntity> findTopByCompanyIdAndEmployeeIdAndConsentGivenTrueAndWithdrawnAtIsNullOrderByConsentedAtDesc(
        UUID companyId, UUID employeeId
    );
}
