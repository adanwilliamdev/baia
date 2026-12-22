package com.portfolio.baia.tenant;

import com.portfolio.baia.common.ApiException;
import com.portfolio.baia.multitenancy.TenantContext;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** Resolve a entidade Tenant da requisição atual (a partir do schema no TenantContext). */
@Component
@RequiredArgsConstructor
public class CurrentTenant {

    private final TenantRepository tenantRepository;

    public Tenant require() {
        String schema = TenantContext.requireTenantId();
        return tenantRepository.findBySchemaName(schema)
                .orElseThrow(() -> ApiException.notFound("Tenant not found"));
    }

    /**
     * Igual a {@link #require()}, mas trava a linha do tenant até o fim da transação atual.
     * Use antes de "contar e inserir" para que os limites do plano não sejam ultrapassados
     * por requisições simultâneas.
     */
    public Tenant requireForUpdate() {
        String schema = TenantContext.requireTenantId();
        return tenantRepository.findBySchemaNameForUpdate(schema)
                .orElseThrow(() -> ApiException.notFound("Tenant not found"));
    }
}
