package com.portfolio.baia.tenant;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.time.Instant;

/**
 * Libera slugs presos por cadastros interrompidos. Se o processo morre entre a reserva do slug e a
 * ativação do tenant, a linha fica com {@code provisioning=true} para sempre e ninguém mais consegue
 * usar aquele slug. Este job remove o schema e a linha das reservas mais velhas que
 * {@code app.tenants.provisioning-timeout} (padrão 15 minutos; um cadastro normal leva segundos).
 *
 * <p>Segurança contra corrida: a linha é travada ({@code FOR UPDATE}) e reconferida dentro da
 * transação. Um cadastro lento que tente ativar o tenant depois fica bloqueado até o commit daqui e
 * então falha, caindo na compensação normal do {@link TenantService}. O slug só é liberado no commit,
 * depois do schema removido, então um novo cadastro do mesmo slug nunca tem o schema apagado debaixo dele.
 */
@Slf4j
@Component
public class ProvisioningReaper {

    private final TenantRepository tenantRepository;
    private final TenantSchemaProvisioner provisioner;
    private final TenantDirectory directory;
    private final TransactionTemplate transactionTemplate;
    private final Duration timeout;

    public ProvisioningReaper(TenantRepository tenantRepository,
                              TenantSchemaProvisioner provisioner,
                              TenantDirectory directory,
                              PlatformTransactionManager transactionManager,
                              @Value("${app.tenants.provisioning-timeout:15m}") Duration timeout) {
        this.tenantRepository = tenantRepository;
        this.provisioner = provisioner;
        this.directory = directory;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
        this.timeout = timeout;
    }

    @Scheduled(fixedDelayString = "PT10M", initialDelayString = "PT2M")
    public void scheduledReap() {
        try {
            reap();
        } catch (RuntimeException e) {
            // um erro aqui não pode derrubar o agendador; a próxima rodada tenta de novo
            log.error("Provisioning reaper failed", e);
        }
    }

    /** @return quantas reservas órfãs foram removidas */
    public int reap() {
        Instant cutoff = Instant.now().minus(timeout);
        int reaped = 0;
        for (Tenant stale : tenantRepository.findAllByProvisioningTrueAndCreatedAtBefore(cutoff)) {
            Boolean removed;
            try {
                removed = transactionTemplate.execute(status -> tenantRepository.findByIdForUpdate(stale.getId())
                    .filter(Tenant::isProvisioning)   // pode ter sido ativado ou removido desde a consulta
                    .map(locked -> {
                        provisioner.drop(locked.getSchemaName());
                        tenantRepository.delete(locked);
                        return true;
                    })
                    .orElse(false));
            } catch (RuntimeException e) {
                // rollback: o slug continua reservado; segue para os próximos
                log.error("Could not release stale reservation [{}]", stale.getSlug(), e);
                continue;
            }
            if (Boolean.TRUE.equals(removed)) {
                directory.invalidate(stale.getSlug());
                reaped++;
                log.warn("Released stale tenant reservation [{}] (schema [{}] dropped)",
                        stale.getSlug(), stale.getSchemaName());
            }
        }
        return reaped;
    }
}
