package com.lexiontech.lexpunch.repository;

import com.lexiontech.lexpunch.domain.PayrollRecordEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PayrollRecordRepository extends JpaRepository<PayrollRecordEntity, UUID> {
    List<PayrollRecordEntity> findByCompanyIdAndPayMonthOrderByCreatedAtAsc(UUID companyId, String payMonth);
    Optional<PayrollRecordEntity> findByCompanyIdAndEmployeeIdAndPayMonth(UUID companyId, UUID employeeId, String payMonth);
    Optional<PayrollRecordEntity> findByIdAndCompanyId(UUID id, UUID companyId);
}
