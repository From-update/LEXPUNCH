package com.lexiontech.lexpunch.repository;

import com.lexiontech.lexpunch.domain.HolidayEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface HolidayRepository extends JpaRepository<HolidayEntity, UUID> {
    List<HolidayEntity> findByCompanyIdOrderByHolidayDateAsc(UUID companyId);
    List<HolidayEntity> findByCompanyIdAndHolidayDate(UUID companyId, LocalDate date);
    Optional<HolidayEntity> findByIdAndCompanyId(UUID id, UUID companyId);
}
