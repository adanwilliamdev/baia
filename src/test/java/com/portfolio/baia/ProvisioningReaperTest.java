package com.portfolio.baia;

import com.portfolio.baia.tenant.ProvisioningReaper;
import com.portfolio.baia.tenant.Tenant;
import com.portfolio.baia.tenant.TenantRepository;
import com.portfolio.baia.tenant.TenantSchemaProvisioner;
import com.portfolio.baia.tenant.TenantSchemas;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

import static com.portfolio.baia.ApiClient.suffix;
import static org.assertj.core.api.Assertions.assertThat;

/** Cadastros interrompidos (provisioning=true) deixam de prender o slug depois do timeout. */
class ProvisioningReaperTest extends AbstractIntegrationTest {

    @Autowired
    ProvisioningReaper reaper;
    @Autowired
    TenantRepository tenantRepository;
    @Autowired
    TenantSchemaProvisioner provisioner;
    @Autowired
    DataSource dataSource;
    @Value("${local.server.port}")
    int port;

    private Tenant reservation(String slug, boolean provisioning, Instant createdAt) {
        Tenant tenant = new Tenant();
        tenant.setName(slug);
        tenant.setSlug(slug);
        tenant.setSchemaName(TenantSchemas.schemaFor(slug));
        tenant.setActive(!provisioning);
        tenant.setProvisioning(provisioning);
        tenant.setCreatedAt(createdAt);
        provisioner.migrate(tenant.getSchemaName());
        return tenantRepository.saveAndFlush(tenant);
    }

    private boolean schemaExists(String schema) throws Exception {
        try (Connection c = dataSource.getConnection();
             PreparedStatement ps = c.prepareStatement(
                     "SELECT 1 FROM information_schema.schemata WHERE schema_name = ?")) {
            ps.setString(1, schema);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

    @Test
    void removesStaleReservationAndItsSchemaButKeepsFreshOnesAndActiveTenants() throws Exception {
        String s = suffix();
        Tenant stale = reservation("stale_" + s, true, Instant.now().minus(2, ChronoUnit.HOURS));
        Tenant fresh = reservation("fresh_" + s, true, Instant.now());
        Tenant active = reservation("active_" + s, false, Instant.now().minus(2, ChronoUnit.HOURS));

        assertThat(reaper.reap()).isGreaterThanOrEqualTo(1);

        assertThat(tenantRepository.existsBySlug(stale.getSlug())).isFalse();
        assertThat(schemaExists(stale.getSchemaName())).isFalse();

        // reserva recente pode ser um cadastro em andamento; tenant ativo nunca é tocado
        assertThat(tenantRepository.existsBySlug(fresh.getSlug())).isTrue();
        assertThat(schemaExists(fresh.getSchemaName())).isTrue();
        assertThat(tenantRepository.existsBySlug(active.getSlug())).isTrue();
        assertThat(schemaExists(active.getSchemaName())).isTrue();
    }

    @Test
    void slugBecomesAvailableAgainAfterTheReaperRuns() throws Exception {
        String s = suffix();
        String slug = "again_" + s;
        reservation(slug, true, Instant.now().minus(2, ChronoUnit.HOURS));
        ApiClient api = new ApiClient(port);

        // antes: o slug está preso pela reserva órfã
        String body = "{\"tenantName\":\"Again\",\"slug\":\"" + slug + "\",\"adminUsername\":\"admin_" + slug
                + "\",\"adminPassword\":\"" + ApiClient.PASSWORD + "\"}";
        assertThat(api.send("POST", "/api/auth/register-tenant", null, null, body).statusCode()).isEqualTo(409);

        reaper.reap();

        // depois: o cadastro funciona normalmente
        ApiClient.Session session = api.registerTenant(slug, "admin_" + slug);
        assertThat(api.send("GET", "/api/tenant", session.accessToken(), null, null).statusCode()).isEqualTo(200);
    }
}
