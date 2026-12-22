package com.portfolio.baia.tenant;

import com.portfolio.baia.audit.AuditAction;
import com.portfolio.baia.audit.AuditService;
import com.portfolio.baia.multitenancy.TenantContext;
import com.portfolio.baia.security.AuthenticatedUser;
import java.util.function.Function;
import com.portfolio.baia.common.ApiException;
import com.portfolio.baia.user.Role;
import com.portfolio.baia.user.User;
import com.portfolio.baia.user.UserRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;
import java.util.UUID;

@Slf4j
@Service
public class TenantService {

    public record Registration(Tenant tenant, User admin) {
    }

    private final TenantRepository tenantRepository;
    private final UserRepository userRepository;
    private final TenantSchemaProvisioner provisioner;
    private final PasswordEncoder passwordEncoder;
    private final TransactionTemplate transactionTemplate;
    private final TenantDirectory directory;
    private final AuditService auditService;

    public TenantService(TenantRepository tenantRepository,
                         UserRepository userRepository,
                         TenantSchemaProvisioner provisioner,
                         PasswordEncoder passwordEncoder,
                         PlatformTransactionManager transactionManager,
                         TenantDirectory directory,
                         AuditService auditService) {
        this.tenantRepository = tenantRepository;
        this.userRepository = userRepository;
        this.provisioner = provisioner;
        this.passwordEncoder = passwordEncoder;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
        this.directory = directory;
        this.auditService = auditService;
    }

    /**
     * Onboarding self-service em três passos, para que SÓ QUEM RESERVOU O SLUG mexa no schema:
     * <ol>
     *   <li>reserva o slug com um INSERT em public.tenants (active=false, provisioning=true); a
     *       constraint UNIQUE decide o vencedor quando há cadastros simultâneos;</li>
     *   <li>cria o schema e roda as migrations;</li>
     *   <li>cria o primeiro TENANT_ADMIN e ativa o tenant, na mesma transação.</li>
     * </ol>
     * DDL no PostgreSQL/Flyway não participa da transação JPA, então se algo falhar depois da
     * reserva o schema é removido e a reserva liberada (compensação). Quem perde a corrida pela
     * reserva recebe 409 e nunca chega a tocar no schema do vencedor.
     */
    public Registration register(TenantDtos.RegisterTenantRequest request) {
        // atalhos para dar o 409 sem custo; a garantia real é a constraint UNIQUE
        if (tenantRepository.existsBySlug(request.slug())) {
            throw ApiException.conflict("Tenant slug already in use");
        }
        if (userRepository.existsByUsername(request.adminUsername())) {
            throw ApiException.conflict("Username already in use");
        }

        String schema = TenantSchemas.schemaFor(request.slug());
        Tenant reserved = reserveSlug(request, schema);
        try {
            provisioner.migrate(schema);
            return transactionTemplate.execute(status -> activate(reserved.getId(), request));
        } catch (DataIntegrityViolationException e) {
            // o único conflito possível aqui é o username (outro cadastro ganhou a corrida)
            abortProvisioning(reserved, e);
            throw ApiException.conflict("Username already in use");
        } catch (RuntimeException e) {
            abortProvisioning(reserved, e);
            throw e;
        }
    }

    private Tenant reserveSlug(TenantDtos.RegisterTenantRequest request, String schema) {
        try {
            return transactionTemplate.execute(status -> {
                Tenant tenant = new Tenant();
                tenant.setName(request.tenantName());
                tenant.setSlug(request.slug());
                tenant.setSchemaName(schema);
                tenant.setActive(false);
                tenant.setProvisioning(true);
                return tenantRepository.saveAndFlush(tenant);
            });
        } catch (DataIntegrityViolationException e) {
            throw ApiException.conflict("Tenant slug already in use");
        }
    }

    private Registration activate(UUID tenantId, TenantDtos.RegisterTenantRequest request) {
        Tenant tenant = tenantRepository.findById(tenantId)
                .orElseThrow(() -> ApiException.notFound("Tenant not found"));
        User admin = new User();
        admin.setUsername(request.adminUsername());
        admin.setPassword(passwordEncoder.encode(request.adminPassword()));
        admin.setRole(Role.TENANT_ADMIN);
        admin.setTenantId(tenant.getId());
        admin = userRepository.saveAndFlush(admin);
        tenant.setProvisioning(false);
        tenant.setActive(true);
        return new Registration(tenant, admin);
    }

    /** Só é chamado por quem reservou o slug: remove o schema criado e libera a reserva. */
    private void abortProvisioning(Tenant reserved, Exception cause) {
        log.error("Tenant registration failed, dropping schema [{}]", reserved.getSchemaName(), cause);
        try {
            // se o drop falhar, a reserva fica e o ProvisioningReaper tenta de novo
            provisioner.drop(reserved.getSchemaName());
            transactionTemplate.executeWithoutResult(status -> tenantRepository.deleteById(reserved.getId()));
        } catch (RuntimeException e) {
            log.error("Could not release slug reservation [{}]; remove the row from public.tenants manually",
                    reserved.getSlug(), e);
        }
    }

    @Transactional(readOnly = true)
    public List<Tenant> listAll() {
        return tenantRepository.findAllByOrderByCreatedAtAsc();
    }

    /** Invalida o cache só DEPOIS do commit, para que ninguém recarregue o valor antigo no meio. */
    public Tenant setActive(AuthenticatedUser actor, UUID tenantId, boolean active) {
        return changeAndAudit(actor, tenantId, t -> {
            String change = "active " + t.isActive() + " -> " + active;
            t.setActive(active);
            return change;
        });
    }

    public Tenant setPlan(AuthenticatedUser actor, UUID tenantId, Plan plan) {
        return changeAndAudit(actor, tenantId, t -> {
            String change = "plan " + t.getPlan() + " -> " + plan;
            t.setPlan(plan);
            return change;
        });
    }

    /**
     * Altera o tenant e grava a auditoria no schema DELE, na mesma transação. O contexto precisa ser
     * definido antes de a transação abrir, porque é nesse momento que o Hibernate escolhe o schema.
     */
    private Tenant changeAndAudit(AuthenticatedUser actor, UUID tenantId, Function<Tenant, String> change) {
        String schema = tenantRepository.findById(tenantId)
                .orElseThrow(() -> ApiException.notFound("Tenant not found"))
                .getSchemaName();
        String previous = TenantContext.getTenantId();
        TenantContext.setTenantId(schema);
        try {
            Tenant tenant = transactionTemplate.execute(status -> {
                Tenant t = tenantRepository.findById(tenantId)
                        .orElseThrow(() -> ApiException.notFound("Tenant not found"));
                if (t.isProvisioning()) {
                    throw ApiException.conflict("Tenant is still being provisioned");
                }
                auditService.record(actor, AuditAction.UPDATE, "TENANT", t.getId(), change.apply(t));
                return t;
            });
            directory.invalidate(tenant.getSlug());
            return tenant;
        } finally {
            if (previous == null) {
                TenantContext.clear();
            } else {
                TenantContext.setTenantId(previous);
            }
        }
    }
}
