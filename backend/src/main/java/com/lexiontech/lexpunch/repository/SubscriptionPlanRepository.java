package com.lexiontech.lexpunch.repository;

import com.lexiontech.lexpunch.domain.SubscriptionPlanEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SubscriptionPlanRepository extends JpaRepository<SubscriptionPlanEntity, UUID> {
    List<SubscriptionPlanEntity> findByActiveTrueOrderByMonthlyPriceInrAsc();
    Optional<SubscriptionPlanEntity> findByCodeIgnoreCase(String code);
}
