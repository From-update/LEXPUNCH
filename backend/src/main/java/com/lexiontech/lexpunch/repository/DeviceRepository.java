package com.lexiontech.lexpunch.repository;

import com.lexiontech.lexpunch.domain.DeviceEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface DeviceRepository extends JpaRepository<DeviceEntity, UUID> {
    Optional<DeviceEntity> findByCompanyIdAndEmployeeIdAndDeviceIdentifier(UUID companyId, UUID employeeId, String deviceIdentifier);
    Optional<DeviceEntity> findByIdAndCompanyId(UUID id, UUID companyId);
    List<DeviceEntity> findByCompanyIdAndEmployeeIdAndRevokedFalse(UUID companyId, UUID employeeId);
}
