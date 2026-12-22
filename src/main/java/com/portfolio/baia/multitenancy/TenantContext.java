package com.portfolio.baia.multitenancy;

import com.portfolio.baia.common.ApiException;

/** Guarda o NOME DO SCHEMA do tenant da requisição atual (ex.: "tenant_acme"). */
public final class TenantContext {
    private static final ThreadLocal<String> CURRENT_TENANT = new ThreadLocal<>();

    private TenantContext() {
    }

    public static void setTenantId(String tenantId) {
        CURRENT_TENANT.set(tenantId);
    }

    public static String getTenantId() {
        return CURRENT_TENANT.get();
    }

    /** Para operações que só fazem sentido dentro de um tenant. */
    public static String requireTenantId() {
        String tenant = CURRENT_TENANT.get();
        if (tenant == null || tenant.isBlank()) {
            throw ApiException.badRequest(
                    "Tenant context required (platform admins must send the X-Tenant-ID header)");
        }
        return tenant;
    }

    public static void clear() {
        CURRENT_TENANT.remove();
    }
}
