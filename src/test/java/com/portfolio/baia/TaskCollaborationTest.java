package com.portfolio.baia;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;

import java.net.http.HttpResponse;

import static com.portfolio.baia.ApiClient.PASSWORD;
import static com.portfolio.baia.ApiClient.field;
import static com.portfolio.baia.ApiClient.suffix;
import static org.assertj.core.api.Assertions.assertThat;

/** Filtros/ordenação de tarefas e comentários (HTTP + PostgreSQL reais). */
class TaskCollaborationTest extends AbstractIntegrationTest {

    @Value("${local.server.port}")
    int port;

    private ApiClient api;

    @BeforeEach
    void setUp() {
        api = new ApiClient(port);
    }

    private String createTask(String token, String projectId, String json) throws Exception {
        HttpResponse<String> r = api.send("POST", "/api/projects/" + projectId + "/tasks", token, null, json);
        assertThat(r.statusCode()).as(r.body()).isEqualTo(201);
        return field(r.body(), "id");
    }

    private String tasks(String token, String projectId, String query) throws Exception {
        HttpResponse<String> r = api.send("GET", "/api/projects/" + projectId + "/tasks" + query, token, null, null);
        assertThat(r.statusCode()).as(r.body()).isEqualTo(200);
        return r.body();
    }

    // ------------------------------------------------------------ filtros

    @Test
    void filtersByPriorityTextOverdueAndDueDate() throws Exception {
        String s = suffix();
        ApiClient.Session a = api.registerTenant("flt_" + s, "admin_flt_" + s);
        String project = api.createProject(a.accessToken(), "Filtros");

        createTask(a.accessToken(), project,
                "{\"title\":\"Atrasada alta\",\"priority\":\"HIGH\",\"dueDate\":\"2000-01-01\"}");
        String doneId = createTask(a.accessToken(), project,
                "{\"title\":\"Atrasada concluida\",\"dueDate\":\"2000-01-02\"}");
        api.send("PATCH", "/api/tasks/" + doneId + "/status", a.accessToken(), null, "{\"status\":\"DONE\"}");
        createTask(a.accessToken(), project,
                "{\"title\":\"Futura\",\"description\":\"relatorio 100%_final\",\"priority\":\"LOW\",\"dueDate\":\"2999-01-01\"}");
        createTask(a.accessToken(), project, "{\"title\":\"Sem prazo\"}");

        // prioridade
        String high = tasks(a.accessToken(), project, "?priority=HIGH");
        assertThat(high).contains("Atrasada alta").doesNotContain("Futura").doesNotContain("Sem prazo");

        // atrasadas: prazo vencido e não concluídas
        String overdue = tasks(a.accessToken(), project, "?overdue=true");
        assertThat(overdue).contains("Atrasada alta").doesNotContain("Atrasada concluida")
                .doesNotContain("Futura").doesNotContain("Sem prazo");

        // prazo anterior a uma data (tarefas sem prazo ficam de fora)
        String before = tasks(a.accessToken(), project, "?dueBefore=3000-01-01");
        assertThat(before).contains("Atrasada alta").contains("Futura").doesNotContain("Sem prazo");

        // busca em título e descrição, sem diferenciar maiúsculas
        assertThat(tasks(a.accessToken(), project, "?q=FUTURA")).contains("Futura").doesNotContain("Atrasada alta");
        assertThat(tasks(a.accessToken(), project, "?q=relatorio")).contains("Futura").doesNotContain("Sem prazo");

        // % e _ são literais, não curingas: "100%_final" acha só a tarefa certa, "%" sozinho não acha tudo
        assertThat(tasks(a.accessToken(), project, "?q=100%25_final")).contains("Futura");
        assertThat(tasks(a.accessToken(), project, "?q=%25")).contains("\"totalElements\":1");
    }

    @Test
    void sortsByWhitelistedFieldsAndRejectsOthers() throws Exception {
        String s = suffix();
        ApiClient.Session a = api.registerTenant("srt_" + s, "admin_srt_" + s);
        String project = api.createProject(a.accessToken(), "Ordenacao");
        createTask(a.accessToken(), project, "{\"title\":\"Bravo\"}");
        createTask(a.accessToken(), project, "{\"title\":\"Alfa\"}");

        String asc = tasks(a.accessToken(), project, "?sort=title&dir=asc");
        assertThat(asc.indexOf("Alfa")).isLessThan(asc.indexOf("Bravo"));
        String desc = tasks(a.accessToken(), project, "?sort=title&dir=desc");
        assertThat(desc.indexOf("Bravo")).isLessThan(desc.indexOf("Alfa"));

        assertThat(api.send("GET", "/api/projects/" + project + "/tasks?sort=createdBy", a.accessToken(), null, null)
                .statusCode()).isEqualTo(400);
        assertThat(api.send("GET", "/api/projects/" + project + "/tasks?dueBefore=not-a-date", a.accessToken(), null,
                null).statusCode()).isEqualTo(400);
    }

    @Test
    void mineAcceptsTheSameFilters() throws Exception {
        String s = suffix();
        ApiClient.Session a = api.registerTenant("min_" + s, "admin_min_" + s);
        String project = api.createProject(a.accessToken(), "Minhas");
        String memberId = api.createUser(a.accessToken(), "member_min_" + s, "MEMBER");
        createTask(a.accessToken(), project,
                "{\"title\":\"Urgente\",\"priority\":\"HIGH\",\"assigneeId\":\"" + memberId + "\"}");
        createTask(a.accessToken(), project,
                "{\"title\":\"Tranquila\",\"priority\":\"LOW\",\"assigneeId\":\"" + memberId + "\"}");

        String member = field(api.login("member_min_" + s, PASSWORD).body(), "accessToken");
        String mine = api.send("GET", "/api/tasks/mine?priority=HIGH", member, null, null).body();
        assertThat(mine).contains("Urgente").doesNotContain("Tranquila");
    }

    // ------------------------------------------------------------ comentários

    @Test
    void commentLifecyclePermissionsAndAudit() throws Exception {
        String s = suffix();
        ApiClient.Session admin = api.registerTenant("cmt_" + s, "admin_cmt_" + s);
        String project = api.createProject(admin.accessToken(), "Comentarios");
        String task = createTask(admin.accessToken(), project, "{\"title\":\"Discutir\"}");
        api.createUser(admin.accessToken(), "member_cmt_" + s, "MEMBER");
        api.createUser(admin.accessToken(), "other_cmt_" + s, "MEMBER");
        String member = field(api.login("member_cmt_" + s, PASSWORD).body(), "accessToken");
        String other = field(api.login("other_cmt_" + s, PASSWORD).body(), "accessToken");

        // qualquer usuário do tenant comenta; corpo vazio é rejeitado
        HttpResponse<String> created = api.send("POST", "/api/tasks/" + task + "/comments", member, null,
                "{\"body\":\"  Primeiro comentario  \"}");
        assertThat(created.statusCode()).as(created.body()).isEqualTo(201);
        assertThat(created.body()).contains("\"body\":\"Primeiro comentario\"")
                .contains("\"authorUsername\":\"member_cmt_" + s + "\"");
        String commentId = field(created.body(), "id");
        assertThat(api.send("POST", "/api/tasks/" + task + "/comments", member, null, "{\"body\":\"   \"}")
                .statusCode()).isEqualTo(400);

        // ordem cronológica
        api.send("POST", "/api/tasks/" + task + "/comments", admin.accessToken(), null, "{\"body\":\"Segundo\"}");
        String list = api.send("GET", "/api/tasks/" + task + "/comments", other, null, null).body();
        assertThat(list.indexOf("Primeiro comentario")).isLessThan(list.indexOf("Segundo"));

        // só o autor edita (nem o admin)
        assertThat(api.send("PUT", "/api/comments/" + commentId, other, null, "{\"body\":\"hack\"}").statusCode())
                .isEqualTo(403);
        assertThat(api.send("PUT", "/api/comments/" + commentId, admin.accessToken(), null, "{\"body\":\"hack\"}")
                .statusCode()).isEqualTo(403);
        HttpResponse<String> edited = api.send("PUT", "/api/comments/" + commentId, member, null,
                "{\"body\":\"Editado\"}");
        assertThat(edited.statusCode()).as(edited.body()).isEqualTo(200);
        assertThat(edited.body()).contains("\"body\":\"Editado\"");

        // outro membro não remove; o admin (moderação) remove
        assertThat(api.send("DELETE", "/api/comments/" + commentId, other, null, null).statusCode()).isEqualTo(403);
        assertThat(api.send("DELETE", "/api/comments/" + commentId, admin.accessToken(), null, null).statusCode())
                .isEqualTo(204);
        assertThat(api.send("DELETE", "/api/comments/" + commentId, admin.accessToken(), null, null).statusCode())
                .isEqualTo(404);

        // auditoria registra o ciclo sem copiar o texto do comentário
        String audit = api.send("GET", "/api/audit?entityType=COMMENT", admin.accessToken(), null, null).body();
        assertThat(audit).contains("\"action\":\"CREATE\"").contains("\"action\":\"UPDATE\"")
                .contains("\"action\":\"DELETE\"").doesNotContain("Editado");
    }

    @Test
    void commentsAreIsolatedByTenantAndRemovedWithTheTask() throws Exception {
        String s = suffix();
        ApiClient.Session a = api.registerTenant("cia_" + s, "admin_cia_" + s);
        ApiClient.Session b = api.registerTenant("cib_" + s, "admin_cib_" + s);
        String project = api.createProject(a.accessToken(), "Isolamento");
        String task = createTask(a.accessToken(), project, "{\"title\":\"Privada\"}");
        String commentId = field(api.send("POST", "/api/tasks/" + task + "/comments", a.accessToken(), null,
                "{\"body\":\"segredo\"}").body(), "id");

        // outro tenant não enxerga a tarefa, os comentários nem consegue mexer neles
        assertThat(api.send("GET", "/api/tasks/" + task + "/comments", b.accessToken(), null, null).statusCode())
                .isEqualTo(404);
        assertThat(api.send("POST", "/api/tasks/" + task + "/comments", b.accessToken(), null, "{\"body\":\"x\"}")
                .statusCode()).isEqualTo(404);
        assertThat(api.send("DELETE", "/api/comments/" + commentId, b.accessToken(), null, null).statusCode())
                .isEqualTo(404);

        // apagar a tarefa leva os comentários junto (ON DELETE CASCADE)
        assertThat(api.send("DELETE", "/api/tasks/" + task, a.accessToken(), null, null).statusCode()).isEqualTo(204);
        assertThat(api.send("PUT", "/api/comments/" + commentId, a.accessToken(), null, "{\"body\":\"x\"}")
                .statusCode()).isEqualTo(404);
    }
}
