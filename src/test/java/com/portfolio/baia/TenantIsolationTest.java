package com.portfolio.baia;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/** Fluxo ponta a ponta, usando HTTP real e PostgreSQL real. */
class TenantIsolationTest extends AbstractIntegrationTest {

    private static final Pattern STRING_FIELD = Pattern.compile("\"%s\"\\s*:\\s*\"([^\"]+)\"");

    @Value("${local.server.port}")
    int port;

    private final HttpClient http = HttpClient.newHttpClient();

    @Test
    void tenantsCannotSeeEachOthersData() throws Exception {
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        String slugA = "acme_" + suffix;
        String slugB = "globex_" + suffix;

        String tokenA = registerTenant(slugA, "admin_a_" + suffix);
        String tokenB = registerTenant(slugB, "admin_b_" + suffix);

        HttpResponse<String> created = send("POST", "/api/projects", tokenA, null,
                "{\"name\":\"Projeto da Acme\",\"description\":\"segredo\"}");
        assertThat(created.statusCode()).isEqualTo(201);
        String projectId = field(created.body(), "id");

        // A enxerga o próprio projeto
        HttpResponse<String> listA = send("GET", "/api/projects", tokenA, null, null);
        assertThat(listA.statusCode()).isEqualTo(200);
        assertThat(listA.body()).contains("Projeto da Acme");

        // B não enxerga nada de A: nem na lista nem por id
        HttpResponse<String> listB = send("GET", "/api/projects", tokenB, null, null);
        assertThat(listB.statusCode()).isEqualTo(200);
        assertThat(listB.body()).doesNotContain("Projeto da Acme");
        assertThat(send("GET", "/api/projects/" + projectId, tokenB, null, null).statusCode()).isEqualTo(404);
    }

    @Test
    void tenantHeaderCannotBeUsedToCrossTenants() throws Exception {
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        String tokenA = registerTenant("alpha_" + suffix, "admin_alpha_" + suffix);
        registerTenant("beta_" + suffix, "admin_beta_" + suffix);

        HttpResponse<String> response = send("GET", "/api/projects", tokenA, "beta_" + suffix, null);
        assertThat(response.statusCode()).isEqualTo(403);
    }

    @Test
    void protectedEndpointsRequireAuthentication() throws Exception {
        assertThat(send("GET", "/api/projects", null, null, null).statusCode()).isEqualTo(401);
        assertThat(send("GET", "/api/projects", "not-a-jwt", null, null).statusCode()).isEqualTo(401);
    }

    @Test
    void tenantUserCannotUsePlatformEndpoints() throws Exception {
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        String token = registerTenant("solo_" + suffix, "admin_solo_" + suffix);
        assertThat(send("GET", "/api/admin/tenants", token, null, null).statusCode()).isEqualTo(403);
    }

    @Test
    void platformAdminCanDisableTenant() throws Exception {
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        String tenantToken = registerTenant("gone_" + suffix, "admin_gone_" + suffix);

        HttpResponse<String> login = send("POST", "/api/auth/login", null, null,
                "{\"username\":\"root\",\"password\":\"root-password-123\"}");
        assertThat(login.statusCode()).isEqualTo(200);
        String platformToken = field(login.body(), "accessToken");

        HttpResponse<String> tenants = send("GET", "/api/admin/tenants", platformToken, null, null);
        assertThat(tenants.statusCode()).isEqualTo(200);
        Matcher m = Pattern.compile("\\{\"id\":\"([^\"]+)\"[^}]*\"slug\":\"gone_" + suffix + "\"").matcher(tenants.body());
        assertThat(m.find()).as("tenant listed").isTrue();

        HttpResponse<String> disabled = send("PATCH", "/api/admin/tenants/" + m.group(1) + "/status",
                platformToken, null, "{\"active\":false}");
        assertThat(disabled.statusCode()).isEqualTo(200);

        // token antigo deixa de funcionar imediatamente
        assertThat(send("GET", "/api/projects", tenantToken, null, null).statusCode()).isEqualTo(403);
    }

    @Test
    void duplicateSlugIsRejected() throws Exception {
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        registerTenant("dup_" + suffix, "admin_dup_" + suffix);
        HttpResponse<String> again = send("POST", "/api/auth/register-tenant", null, null,
                registerBody("dup_" + suffix, "other_admin_" + suffix));
        assertThat(again.statusCode()).isEqualTo(409);
    }

    // ------------------------------------------------------------------ helpers

    private String registerTenant(String slug, String adminUsername) throws Exception {
        HttpResponse<String> response = send("POST", "/api/auth/register-tenant", null, null,
                registerBody(slug, adminUsername));
        assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
        return field(response.body(), "accessToken");
    }

    private static String registerBody(String slug, String adminUsername) {
        return "{\"tenantName\":\"" + slug + " Inc\",\"slug\":\"" + slug + "\","
                + "\"adminUsername\":\"" + adminUsername + "\",\"adminPassword\":\"password-123\"}";
    }

    private static String field(String json, String name) {
        Matcher matcher = Pattern.compile(STRING_FIELD.pattern().formatted(name)).matcher(json);
        assertThat(matcher.find()).as("field " + name + " in " + json).isTrue();
        return matcher.group(1);
    }

    private HttpResponse<String> send(String method, String path, String token, String tenantHeader, String body)
            throws IOException, InterruptedException {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header("Content-Type", "application/json")
                .method(method, body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body));
        if (token != null) {
            builder.header("Authorization", "Bearer " + token);
        }
        if (tenantHeader != null) {
            builder.header("X-Tenant-ID", tenantHeader);
        }
        return http.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }
}
