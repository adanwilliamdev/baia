package com.portfolio.baia;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/** Cliente HTTP mínimo para os testes de integração (sem dependência de JSON). */
final class ApiClient {

    record Session(String accessToken, String refreshToken, String slug, String adminUsername) {
    }

    static final String ROOT_USER = "root";
    static final String ROOT_PASSWORD = "root-password-123";
    static final String PASSWORD = "password-123";

    private final HttpClient http = HttpClient.newHttpClient();
    private final int port;

    ApiClient(int port) {
        this.port = port;
    }

    static String suffix() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 8);
    }

    Session registerTenant(String slug, String adminUsername) throws Exception {
        String body = "{\"tenantName\":\"" + slug + " Inc\",\"slug\":\"" + slug + "\","
                + "\"adminUsername\":\"" + adminUsername + "\",\"adminPassword\":\"" + PASSWORD + "\"}";
        HttpResponse<String> response = send("POST", "/api/auth/register-tenant", null, null, body);
        assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
        return new Session(field(response.body(), "accessToken"), field(response.body(), "refreshToken"),
                slug, adminUsername);
    }

    HttpResponse<String> login(String username, String password) throws Exception {
        return send("POST", "/api/auth/login", null, null,
                "{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}");
    }

    String platformToken() throws Exception {
        HttpResponse<String> response = login(ROOT_USER, ROOT_PASSWORD);
        assertThat(response.statusCode()).isEqualTo(200);
        return field(response.body(), "accessToken");
    }

    /** Id do tenant (public.tenants) a partir do slug, via endpoint de plataforma. */
    String tenantId(String platformToken, String slug) throws Exception {
        HttpResponse<String> tenants = send("GET", "/api/admin/tenants", platformToken, null, null);
        Matcher m = Pattern.compile("\\{\"id\":\"([^\"]+)\"[^}]*\"slug\":\"" + slug + "\"").matcher(tenants.body());
        assertThat(m.find()).as("tenant " + slug + " listed").isTrue();
        return m.group(1);
    }

    String createProject(String token, String name) throws Exception {
        HttpResponse<String> response = send("POST", "/api/projects", token, null, "{\"name\":\"" + name + "\"}");
        assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
        return field(response.body(), "id");
    }

    String createUser(String token, String username, String role) throws Exception {
        HttpResponse<String> response = send("POST", "/api/users", token, null,
                "{\"username\":\"" + username + "\",\"password\":\"" + PASSWORD + "\",\"role\":\"" + role + "\"}");
        assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
        return field(response.body(), "id");
    }

    static String field(String json, String name) {
        Matcher matcher = Pattern.compile("\"" + name + "\"\\s*:\\s*\"([^\"]+)\"").matcher(json);
        assertThat(matcher.find()).as("field " + name + " in " + json).isTrue();
        return matcher.group(1);
    }

    HttpResponse<String> send(String method, String path, String token, String tenantHeader, String body)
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
