package com.portfolio.baia.tenant;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TenantRepository extends JpaRepository<Tenant, UUID> {

    Optional<Tenant> findBySlug(String slug);

    Optional<Tenant> findBySchemaName(String schemaName);

    boolean existsBySlug(String slug);

    /** Reservas de slug que nunca viraram tenant ativo (cadastro interrompido). */
    List<Tenant> findAllByProvisioningTrueAndCreatedAtBefore(Instant cutoff);

    List<Tenant> findAllByOrderByCreatedAtAsc();

    /**
     * Trava a linha do tenant até o fim da transação. Serve para serializar "contar e inserir"
     * nas verificações de limite do plano. Só pode ser chamado dentro de uma transação.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from Tenant t where t.id = :id")
    Optional<Tenant> findByIdForUpdate(@Param("id") UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from Tenant t where t.schemaName = :schema")
    Optional<Tenant> findBySchemaNameForUpdate(@Param("schema") String schema);
}
