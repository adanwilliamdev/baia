package com.portfolio.baia.user;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface UserRepository extends JpaRepository<User, UUID> {

    Optional<User> findByUsername(String username);

    boolean existsByUsername(String username);

    boolean existsByRole(Role role);

    long countByTenantId(UUID tenantId);

    Page<User> findAllByTenantId(UUID tenantId, Pageable pageable);

    Page<User> findAllByTenantIdAndEnabledTrue(UUID tenantId, Pageable pageable);

    Optional<User> findByIdAndTenantId(UUID id, UUID tenantId);
}
