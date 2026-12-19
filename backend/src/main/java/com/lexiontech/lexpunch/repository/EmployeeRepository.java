package com.lexiontech.lexpunch.repository;

import com.lexiontech.lexpunch.domain.EmployeeEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface EmployeeRepository extends JpaRepository<EmployeeEntity, UUID>, JpaSpecificationExecutor<EmployeeEntity> {
    Optional<EmployeeEntity> findByUserIdAndDeletedAtIsNull(UUID userId);
    Optional<EmployeeEntity> findByIdAndCompanyIdAndDeletedAtIsNull(UUID id, UUID companyId);
    Page<EmployeeEntity> findByCompanyIdAndDeletedAtIsNull(UUID companyId, Pageable pageable);
    List<EmployeeEntity> findByCompanyIdAndStatusAndDeletedAtIsNull(UUID companyId, String status);
    long countByCompanyIdAndStatusAndDeletedAtIsNull(UUID companyId, String status);
    boolean existsByCompanyIdAndEmployeeCodeAndDeletedAtIsNull(UUID companyId, String employeeCode);
    boolean existsByCompanyIdAndWorkEmailIgnoreCaseAndDeletedAtIsNull(UUID companyId, String workEmail);
}
