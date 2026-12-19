package com.lexiontech.lexpunch.repository;

import com.lexiontech.lexpunch.domain.SubscriptionEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SubscriptionRepository extends JpaRepository<SubscriptionEntity, UUID> {
    Optional<SubscriptionEntity> findTopByCompanyIdOrderByCreatedAtDesc(UUID companyId);
    List<SubscriptionEntity> findByStatusAndCurrentPeriodEndBefore(String status, Instant cutoff);
}
