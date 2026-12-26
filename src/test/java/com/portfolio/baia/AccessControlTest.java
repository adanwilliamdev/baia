package com.portfolio.baia;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;

import static com.portfolio.baia.ApiClient.PASSWORD;
import static com.portfolio.baia.ApiClient.field;
import static com.portfolio.baia.ApiClient.suffix;
import static org.assertj.core.api.Assertions.assertThat;

/** Revogação imediata de acesso, permissões de exclusão, lista de membros e versão obrigatória. */
class AccessControlTest extends AbstractIntegrationTest {

    @Value("${local.server.port}")
    int port;

    private ApiClient api;

    @BeforeEach
    void setUp() {
        api = new ApiClient(port);
    }

    private int status(String method, String path, String token, String body) throws Exception {
        return api.send(method, path, token, null, body).statusCode();
    }

    private String token(String username) throws Exception {
        return field(api.login(username, PASSWORD).body(), "accessToken");
    }

    @Test
    void demotedAdminLosesPowerImmediately() throws Exception {
        String s = suffix();
        var owner = api.registerTenant("rev_" + s, "owner_" + s);
        String otherId = api.createUser(owner.accessToken(), "other_" + s, "TENANT_ADMIN");
        String other = token("other_" + s);

        assertThat(status("PATCH", "/api/users/" + otherId, owner.accessToken(), "{\"role\":\"MEMBER\"}"))
                .isEqualTo(200);

        // mesmo access token, emitido quando ainda era administrador
        assertThat(status("POST", "/api/users", other,
                "{\"username\":\"door_" + s + "\",\"password\":\"" + PASSWORD + "\",\"role\":\"TENANT_ADMIN\"}"))
                .isEqualTo(403);
        assertThat(status("GET", "/api/audit", other, null)).isEqualTo(403);
    }

    @Test
    void disabledOrDeletedUserIsRejectedImmediately() throws Exception {
        String s = suffix();
        var admin = api.registerTenant("off_" + s, "admin_off_" + s);
        String firstId = api.createUser(admin.accessToken(), "first_" + s, "MEMBER");
        String secondId = api.createUser(admin.accessToken(), "second_" + s, "MEMBER");
        String first = token("first_" + s);
        String second = token("second_" + s);

        status("PATCH", "/api/users/" + firstId, admin.accessToken(), "{\"enabled\":false}");
        status("DELETE", "/api/users/" + secondId, admin.accessToken(), null);

        assertThat(status("GET", "/api/projects", first, null)).isEqualTo(401);
        assertThat(status("GET", "/api/projects", second, null)).isEqualTo(401);
    }

    @Test
    void memberOnlyDeletesOwnTasks() throws Exception {
        String s = suffix();
        var admin = api.registerTenant("del_" + s, "admin_del_" + s);
        api.createUser(admin.accessToken(), "mem_" + s, "MEMBER");
        String member = token("mem_" + s);
        String project = api.createProject(admin.accessToken(), "P");
        String path = "/api/projects/" + project + "/tasks";

        String fromAdmin = field(api.send("POST", path, admin.accessToken(), null, "{\"title\":\"A\"}").body(), "id");
        String own = field(api.send("POST", path, member, null, "{\"title\":\"M\"}").body(), "id");

        assertThat(status("DELETE", "/api/tasks/" + fromAdmin, member, null)).isEqualTo(403);
        assertThat(status("DELETE", "/api/tasks/" + own, member, null)).isEqualTo(204);
        assertThat(status("DELETE", "/api/tasks/" + fromAdmin, admin.accessToken(), null)).isEqualTo(204);
    }

    @Test
    void membersListShowsOnlyActiveUsersOfTheTenant() throws Exception {
        String s = suffix();
        var admin = api.registerTenant("lst_" + s, "admin_lst_" + s);
        api.registerTenant("out_" + s, "admin_out_" + s);
        api.createUser(admin.accessToken(), "act_" + s, "MEMBER");
        String goneId = api.createUser(admin.accessToken(), "gone_" + s, "MEMBER");
        status("PATCH", "/api/users/" + goneId, admin.accessToken(), "{\"enabled\":false}");

        String body = api.send("GET", "/api/members", token("act_" + s), null, null).body();

        assertThat(body).contains("act_" + s).contains("admin_lst_" + s)
                .doesNotContain("gone_" + s).doesNotContain("admin_out_" + s)
                .doesNotContain("role").doesNotContain("password");
    }

    @Test
    void updateRequiresVersion() throws Exception {
        String s = suffix();
        var admin = api.registerTenant("ver_" + s, "admin_ver_" + s);
        String project = api.createProject(admin.accessToken(), "P");
        String task = field(api.send("POST", "/api/projects/" + project + "/tasks", admin.accessToken(), null,
                "{\"title\":\"T\"}").body(), "id");

        assertThat(status("PUT", "/api/tasks/" + task, admin.accessToken(), "{\"title\":\"X\"}")).isEqualTo(400);
        assertThat(status("PUT", "/api/projects/" + project, admin.accessToken(), "{\"name\":\"X\"}"))
                .isEqualTo(400);
        assertThat(status("PUT", "/api/projects/" + project, admin.accessToken(),
                "{\"name\":\"X\",\"version\":0}")).isEqualTo(200);
    }
}
