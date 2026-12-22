package com.portfolio.baia;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.web.server.LocalServerPort;

import static com.portfolio.baia.ApiClient.PASSWORD;
import static com.portfolio.baia.ApiClient.field;
import static com.portfolio.baia.ApiClient.suffix;
import static org.assertj.core.api.Assertions.assertThat;

class HardeningTest extends AbstractIntegrationTest {

    @LocalServerPort
    int port;

    ApiClient api;

    @BeforeEach
    void setUp() {
        api = new ApiClient(port);
    }

    private int refresh(String token) throws Exception {
        return api.send("POST", "/api/auth/refresh", null, null,
                "{\"refreshToken\":\"" + token + "\"}").statusCode();
    }

    @Test
    void oldTokenAfterPasswordChangeDoesNotKillNewSessions() throws Exception {
        String s = suffix();
        var admin = api.registerTenant("old_" + s, "admin_old_" + s);
        assertThat(api.send("POST", "/api/me/password", admin.accessToken(), null,
                "{\"currentPassword\":\"" + PASSWORD + "\",\"newPassword\":\"brand-new-pass-1\"}")
                .statusCode()).isEqualTo(204);
        String fresh = field(api.login(admin.adminUsername(), "brand-new-pass-1").body(), "refreshToken");

        assertThat(refresh(admin.refreshToken())).isEqualTo(401);
        assertThat(refresh(fresh)).isEqualTo(200);
    }

    @Test
    void memberCannotDeleteProjectsAndDisabledAssigneeDoesNotBlockEdits() throws Exception {
        String s = suffix();
        var admin = api.registerTenant("hard_" + s, "admin_hard_" + s);
        String memberId = api.createUser(admin.accessToken(), "member_" + s, "MEMBER");
        String member = field(api.login("member_" + s, PASSWORD).body(), "accessToken");
        String project = api.createProject(admin.accessToken(), "P");

        assertThat(api.send("DELETE", "/api/projects/" + project, member, null, null).statusCode())
                .isEqualTo(403);

        var created = api.send("POST", "/api/projects/" + project + "/tasks", admin.accessToken(), null,
                "{\"title\":\"T\",\"assigneeId\":\"" + memberId + "\"}");
        assertThat(created.statusCode()).isEqualTo(201);
        String task = "/api/tasks/" + field(created.body(), "id");
        api.send("PATCH", "/api/users/" + memberId, admin.accessToken(), null, "{\"enabled\":false}");

        String edit = "{\"title\":\"T2\",\"assigneeId\":\"" + memberId + "\",\"version\":0}";
        assertThat(api.send("PUT", task, admin.accessToken(), null, edit).statusCode()).isEqualTo(200);
        // a mesma versão agora está velha
        assertThat(api.send("PUT", task, admin.accessToken(), null, edit).statusCode()).isEqualTo(409);

        assertThat(api.send("DELETE", "/api/users/" + memberId, admin.accessToken(), null, null).statusCode())
                .isEqualTo(204);
        assertThat(api.send("GET", task, admin.accessToken(), null, null).body()).doesNotContain(memberId);
    }

    @Test
    void passwordOver72BytesIsRejectedAsBadRequest() throws Exception {
        String s = suffix();
        var admin = api.registerTenant("byte_" + s, "admin_byte_" + s);
        var response = api.send("POST", "/api/users", admin.accessToken(), null,
                "{\"username\":\"long_" + s + "\",\"password\":\"" + "\\u00e7".repeat(40) + "\"}");
        assertThat(response.statusCode()).isEqualTo(400);
    }

    @Test
    void planChangeIsAudited() throws Exception {
        String s = suffix();
        var admin = api.registerTenant("plan_" + s, "admin_plan_" + s);
        String root = api.platformToken();
        String id = api.tenantId(root, "plan_" + s);

        assertThat(api.send("PATCH", "/api/admin/tenants/" + id + "/plan", root, null, "{\"plan\":\"PRO\"}")
                .statusCode()).isEqualTo(200);
        assertThat(api.send("GET", "/api/audit?entityType=TENANT", admin.accessToken(), null, null).body())
                .contains("plan FREE -> PRO");
    }
}
