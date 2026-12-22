package com.portfolio.baia.audit;

import com.portfolio.baia.multitenancy.TenantContext;
import com.portfolio.baia.security.AuthenticatedUser;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/**
 * Registra eventos no schema do tenant, NA MESMA transação da operação auditada (se a operação
 * falhar, o evento some junto). Fora de um contexto de tenant (ex.: PLATFORM_ADMIN sem
 * X-Tenant-ID) não há onde gravar, então é um no-op.
 */
@Service
@RequiredArgsConstructor
public class AuditService {

    private static final int MAX_DETAILS = 1000;

    private final AuditEventRepository repository;

    @Transactional
    public void record(AuthenticatedUser actor, AuditAction action, String entityType, UUID entityId, String details) {
        if (TenantContext.getTenantId() == null) {
            return;
        }
        AuditEvent event = new AuditEvent();
        if (actor != null) {
            event.setActorId(actor.userId());
            event.setActorUsername(actor.username());
        }
        event.setAction(action);
        event.setEntityType(entityType);
        event.setEntityId(entityId);
        event.setDetails(details == null || details.length() <= MAX_DETAILS
                ? details : details.substring(0, MAX_DETAILS));
        repository.save(event);
    }

    @Transactional(readOnly = true)
    public Page<AuditEvent> list(String entityType, Pageable pageable) {
        TenantContext.requireTenantId();
        return entityType == null || entityType.isBlank()
                ? repository.findAll(pageable)
                : repository.findAllByEntityType(entityType.trim().toUpperCase(), pageable);
    }
}
