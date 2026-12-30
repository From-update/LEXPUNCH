package com.lexiontech.lexpunch.repository;

import com.lexiontech.lexpunch.domain.UserEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface UserRepository extends JpaRepository<UserEntity, UUID> {
    Optional<UserEntity> findByEmailIgnoreCaseAndDeletedAtIsNull(String email);
    Optional<UserEntity> findByIdAndDeletedAtIsNull(UUID id);
    Optional<UserEntity> findByIdAndCompanyIdAndDeletedAtIsNull(UUID id, UUID companyId);
    boolean existsByEmailIgnoreCase(String email);

    @Query(value = """
        SELECT r.name FROM roles r
        JOIN user_roles ur ON ur.role_id = r.id
        WHERE ur.user_id = :userId
        """, nativeQuery = true)
    List<String> findRoleNamesByUserId(@Param("userId") UUID userId);

    @Query(value = """
        SELECT DISTINCT p.code FROM permissions p
        JOIN role_permissions rp ON rp.permission_id = p.id
        JOIN user_roles ur ON ur.role_id = rp.role_id
        WHERE ur.user_id = :userId
        """, nativeQuery = true)
    List<String> findPermissionCodesByUserId(@Param("userId") UUID userId);

    @Query(value = """
        SELECT u.* FROM users u
        JOIN user_roles ur ON ur.user_id = u.id
        JOIN roles r ON r.id = ur.role_id
        WHERE u.company_id = :companyId
          AND u.deleted_at IS NULL
          AND r.name = 'COMPANY_ADMIN'
        ORDER BY u.created_at ASC
        """, nativeQuery = true)
    List<UserEntity> findCompanyAdminsByCompanyId(@Param("companyId") UUID companyId);
}
