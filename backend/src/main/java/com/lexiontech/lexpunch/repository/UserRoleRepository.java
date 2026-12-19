package com.lexiontech.lexpunch.repository;

import com.lexiontech.lexpunch.domain.UserRoleEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface UserRoleRepository extends JpaRepository<UserRoleEntity, UUID> {
    List<UserRoleEntity> findByUserId(UUID userId);
    void deleteByUserId(UUID userId);
}
