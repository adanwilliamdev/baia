package com.portfolio.baia;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;

import java.net.http.HttpResponse;

import static com.portfolio.baia.ApiClient.PASSWORD;
import static com.portfolio.baia.ApiClient.field;
import static com.portfolio.baia.ApiClient.suffix;
import static org.assertj.core.api.Assertions.assertThat;

/** Refresh tokens, tarefas, planos/limites, gestão de usuários e auditoria (HTTP + PostgreSQL reais). */
class SaasFeaturesTest extends AbstractIntegrationTest {

    @Value("${local.server.port}")
    int port;

    private ApiClient api;

    @BeforeEach
    void setUp() {
        api = new ApiClient(port);
    }

    // ------------------------------------------------------------ refresh tokens

    @Test
    void refreshRotatesAndReuseRevokesEverySession() throws Exception {
        String s = suffix();
        ApiClient.Session session = api.registerTenant("rot_" + s, "admin_rot_" + s);

        HttpResponse<String> first = api.send("POST", "/api/auth/refresh", null, null,
                "{\"refreshToken\":\"" + session.refreshToken() + "\"}");
        assertThat(first.statusCode()).as(first.body()).isEqualTo(200);
        String rotated = field(first.body(), "refreshToken");
        assertThat(rotated).isNotEqualTo(session.refreshToken());

        // o novo access token funciona
        String newAccess = field(first.body(), "accessToken");
        assertThat(api.send("GET", "/api/me", newAccess, null, null).statusCode()).isEqualTo(200);

        // reapresentar o token antigo = reuso: 401 e a cadeia inteira é revogada
        assertThat(api.send("POST", "/api/auth/refresh", null, null,
                "{\"refreshToken\":\"" + session.refreshToken() + "\"}").statusCode()).isEqualTo(401);
        assertThat(api.send("POST", "/api/auth/refresh", null, null,
                "{\"refreshToken\":\"" + rotated + "\"}").statusCode()).isEqualTo(401);
    }

    @Test
    void unknownRefreshTokenIsRejected() throws Exception {
        assertThat(api.send("POST", "/api/auth/refresh", null, null,
                "{\"refreshToken\":\"does-not-exist\"}").statusCode()).isEqualTo(401);
    }

    @Test
    void logoutRevokesTheRefreshToken() throws Exception {
        String s = suffix();
        ApiClient.Session session = api.registerTenant("out_" + s, "admin_out_" + s);

        assertThat(api.send("POST", "/api/auth/logout", null, null,
                "{\"refreshToken\":\"" + session.refreshToken() + "\"}").statusCode()).isEqualTo(204);
        assertThat(api.send("POST", "/api/auth/refresh", null, null,
                "{\"refreshToken\":\"" + session.refreshToken() + "\"}").statusCode()).isEqualTo(401);
    }

    @Test
    void changingPasswordRevokesSessionsAndSwitchesTheLogin() throws Exception {
        String s = suffix();
        ApiClient.Session session = api.registerTenant("pwd_" + s, "admin_pwd_" + s);

        assertThat(api.send("POST", "/api/me/password", session.accessToken(), null,
                "{\"currentPassword\":\"wrong-password\",\"newPassword\":\"brand-new-pass-1\"}").statusCode())
                .isEqualTo(400);

        assertThat(api.send("POST", "/api/me/password", session.accessToken(), null,
                "{\"currentPassword\":\"" + PASSWORD + "\",\"newPassword\":\"brand-new-pass-1\"}").statusCode())
                .isEqualTo(204);

        assertThat(api.send("POST", "/api/auth/refresh", null, null,
                "{\"refreshToken\":\"" + session.refreshToken() + "\"}").statusCode()).isEqualTo(401);
        assertThat(api.login(session.adminUsername(), PASSWORD).statusCode()).isEqualTo(401);
        assertThat(api.login(session.adminUsername(), "brand-new-pass-1").statusCode()).isEqualTo(200);
    }

    // ------------------------------------------------------------ tarefas

    @Test
    void taskLifecycleWithFiltersAndTenantIsolation() throws Exception {
        String s = suffix();
        ApiClient.Session a = api.registerTenant("tka_" + s, "admin_tka_" + s);
        ApiClient.Session b = api.registerTenant("tkb_" + s, "admin_tkb_" + s);
        String projectId = api.createProject(a.accessToken(), "Projeto A");

        HttpResponse<String> created = api.send("POST", "/api/projects/" + projectId + "/tasks", a.accessToken(), null,
                "{\"title\":\"Primeira tarefa\",\"priority\":\"HIGH\",\"dueDate\":\"2030-01-31\"}");
        assertThat(created.statusCode()).as(created.body()).isEqualTo(201);
        assertThat(created.body()).contains("\"status\":\"TODO\"").contains("\"priority\":\"HIGH\"");
        String taskId = field(created.body(), "id");

        HttpResponse<String> moved = api.send("PATCH", "/api/tasks/" + taskId + "/status", a.accessToken(), null,
                "{\"status\":\"DONE\"}");
        assertThat(moved.statusCode()).isEqualTo(200);
        assertThat(moved.body()).contains("\"status\":\"DONE\"");

        String done = api.send("GET", "/api/projects/" + projectId + "/tasks?status=DONE", a.accessToken(), null, null).body();
        String todo = api.send("GET", "/api/projects/" + projectId + "/tasks?status=TODO", a.accessToken(), null, null).body();
        assertThat(done).contains("Primeira tarefa");
        assertThat(todo).doesNotContain("Primeira tarefa");

        // o outro tenant não enxerga a tarefa nem o projeto
        assertThat(api.send("GET", "/api/tasks/" + taskId, b.accessToken(), null, null).statusCode()).isEqualTo(404);
        assertThat(api.send("GET", "/api/projects/" + projectId + "/tasks", b.accessToken(), null, null).statusCode())
                .isEqualTo(404);

        assertThat(api.send("DELETE", "/api/tasks/" + taskId, a.accessToken(), null, null).statusCode()).isEqualTo(204);
        assertThat(api.send("GET", "/api/tasks/" + taskId, a.accessToken(), null, null).statusCode()).isEqualTo(404);
    }

    @Test
    void assigneeMustBelongToTheSameTenantAndAppearsInMine() throws Exception {
        String s = suffix();
        ApiClient.Session a = api.registerTenant("asa_" + s, "admin_asa_" + s);
        ApiClient.Session b = api.registerTenant("asb_" + s, "admin_asb_" + s);
        String projectId = api.createProject(a.accessToken(), "Projeto");

        String memberId = api.createUser(a.accessToken(), "member_asa_" + s, "MEMBER");
        String foreignId = api.createUser(b.accessToken(), "member_asb_" + s, "MEMBER");

        HttpResponse<String> foreign = api.send("POST", "/api/projects/" + projectId + "/tasks", a.accessToken(), null,
                "{\"title\":\"Inválida\",\"assigneeId\":\"" + foreignId + "\"}");
        assertThat(foreign.statusCode()).isEqualTo(400);

        HttpResponse<String> ok = api.send("POST", "/api/projects/" + projectId + "/tasks", a.accessToken(), null,
                "{\"title\":\"Do membro\",\"assigneeId\":\"" + memberId + "\"}");
        assertThat(ok.statusCode()).as(ok.body()).isEqualTo(201);

        String memberToken = field(api.login("member_asa_" + s, PASSWORD).body(), "accessToken");
        String mine = api.send("GET", "/api/tasks/mine", memberToken, null, null).body();
        assertThat(mine).contains("Do membro").doesNotContain("Inválida");
    }

    // ------------------------------------------------------------ planos e limites

    @Test
    void freePlanLimitsProjectsUntilThePlatformUpgradesTheTenant() throws Exception {
        String s = suffix();
        ApiClient.Session session = api.registerTenant("lim_" + s, "admin_lim_" + s);
        for (int i = 1; i <= 3; i++) {
            api.createProject(session.accessToken(), "Projeto " + i);
        }
        HttpResponse<String> blocked = api.send("POST", "/api/projects", session.accessToken(), null,
                "{\"name\":\"Projeto 4\"}");
        assertThat(blocked.statusCode()).isEqualTo(402);

        String usage = api.send("GET", "/api/tenant", session.accessToken(), null, null).body();
        assertThat(usage).contains("\"plan\":\"FREE\"");

        // tenant não pode mudar o próprio plano
        String platform = api.platformToken();
        String tenantId = api.tenantId(platform, session.slug());
        assertThat(api.send("PATCH", "/api/admin/tenants/" + tenantId + "/plan", session.accessToken(), null,
                "{\"plan\":\"PRO\"}").statusCode()).isEqualTo(403);

        HttpResponse<String> upgraded = api.send("PATCH", "/api/admin/tenants/" + tenantId + "/plan", platform, null,
                "{\"plan\":\"PRO\"}");
        assertThat(upgraded.statusCode()).as(upgraded.body()).isEqualTo(200);
        assertThat(api.send("POST", "/api/projects", session.accessToken(), null,
                "{\"name\":\"Projeto 4\"}").statusCode()).isEqualTo(201);
    }

    @Test
    void freePlanLimitsUsers() throws Exception {
        String s = suffix();
        ApiClient.Session session = api.registerTenant("lmu_" + s, "admin_lmu_" + s);
        // o admin já ocupa 1 das 5 vagas do FREE
        for (int i = 1; i <= 4; i++) {
            api.createUser(session.accessToken(), "m" + i + "_" + s, "MEMBER");
        }
        HttpResponse<String> blocked = api.send("POST", "/api/users", session.accessToken(), null,
                "{\"username\":\"m5_" + s + "\",\"password\":\"" + PASSWORD + "\"}");
        assertThat(blocked.statusCode()).isEqualTo(402);
    }

    // ------------------------------------------------------------ usuários

    @Test
    void disablingAUserBlocksLoginAndRefresh() throws Exception {
        String s = suffix();
        ApiClient.Session session = api.registerTenant("dis_" + s, "admin_dis_" + s);
        String memberId = api.createUser(session.accessToken(), "member_dis_" + s, "MEMBER");

        HttpResponse<String> memberLogin = api.login("member_dis_" + s, PASSWORD);
        assertThat(memberLogin.statusCode()).isEqualTo(200);
        String memberRefresh = field(memberLogin.body(), "refreshToken");

        // membro não administra usuários
        assertThat(api.send("GET", "/api/users", field(memberLogin.body(), "accessToken"), null, null).statusCode())
                .isEqualTo(403);

        HttpResponse<String> disabled = api.send("PATCH", "/api/users/" + memberId, session.accessToken(), null,
                "{\"enabled\":false}");
        assertThat(disabled.statusCode()).as(disabled.body()).isEqualTo(200);

        assertThat(api.login("member_dis_" + s, PASSWORD).statusCode()).isEqualTo(403);
        assertThat(api.send("POST", "/api/auth/refresh", null, null,
                "{\"refreshToken\":\"" + memberRefresh + "\"}").statusCode()).isEqualTo(401);
    }

    @Test
    void adminCannotChangeOwnRole() throws Exception {
        String s = suffix();
        ApiClient.Session session = api.registerTenant("own_" + s, "admin_own_" + s);
        String myId = field(api.send("GET", "/api/me", session.accessToken(), null, null).body(), "id");
        assertThat(api.send("PATCH", "/api/users/" + myId, session.accessToken(), null,
                "{\"role\":\"MEMBER\"}").statusCode()).isEqualTo(400);
    }

    // ------------------------------------------------------------ auditoria

    @Test
    void auditTrailRecordsChangesAndIsAdminOnly() throws Exception {
        String s = suffix();
        ApiClient.Session session = api.registerTenant("aud_" + s, "admin_aud_" + s);
        String projectId = api.createProject(session.accessToken(), "Auditado");
        api.send("DELETE", "/api/projects/" + projectId, session.accessToken(), null, null);
        api.createUser(session.accessToken(), "member_aud_" + s, "MEMBER");

        String projects = api.send("GET", "/api/audit?entityType=PROJECT", session.accessToken(), null, null).body();
        assertThat(projects).contains("\"action\":\"CREATE\"").contains("\"action\":\"DELETE\"")
                .contains("Auditado").contains("admin_aud_" + s);

        String all = api.send("GET", "/api/audit", session.accessToken(), null, null).body();
        assertThat(all).contains("\"entityType\":\"USER\"");

        String memberToken = field(api.login("member_aud_" + s, PASSWORD).body(), "accessToken");
        assertThat(api.send("GET", "/api/audit", memberToken, null, null).statusCode()).isEqualTo(403);
    }

    // ------------------------------------------------------------ paginação

    @Test
    void projectListIsPaginated() throws Exception {
        String s = suffix();
        ApiClient.Session session = api.registerTenant("pag_" + s, "admin_pag_" + s);
        api.createProject(session.accessToken(), "P1");
        api.createProject(session.accessToken(), "P2");

        String page = api.send("GET", "/api/projects?page=0&size=1", session.accessToken(), null, null).body();
        assertThat(page).contains("\"totalElements\":2").contains("\"totalPages\":2").contains("\"size\":1");
    }
}
