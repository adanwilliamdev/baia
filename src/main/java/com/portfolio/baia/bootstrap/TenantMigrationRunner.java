package com.portfolio.baia.bootstrap;

import com.portfolio.baia.tenant.Tenant;
import com.portfolio.baia.tenant.TenantRepository;
import com.portfolio.baia.tenant.TenantSchemaProvisioner;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * Ao subir uma versão nova com migrations em db/tenant, aplica-as em TODOS os schemas existentes.
 * Para muitos tenants, considere rodar isso em um job separado do deploy.
 */
@Slf4j
@Component
@Order(1)
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.tenants.migrate-on-startup", havingValue = "true", matchIfMissing = true)
public class TenantMigrationRunner implements ApplicationRunner {

    private final TenantRepository tenantRepository;
    private final TenantSchemaProvisioner provisioner;

    @Override
    public void run(ApplicationArguments args) {
        var tenants = tenantRepository.findAllByOrderByCreatedAtAsc();
        log.info("Migrating {} tenant schema(s)", tenants.size());
        for (Tenant tenant : tenants) {
            provisioner.migrate(tenant.getSchemaName());
        }
    }
}
