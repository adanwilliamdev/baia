package com.portfolio.baia;

import com.portfolio.baia.tenant.Plan;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;

import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static com.portfolio.baia.ApiClient.PASSWORD;
import static com.portfolio.baia.ApiClient.field;
import static com.portfolio.baia.ApiClient.suffix;
import static org.assertj.core.api.Assertions.assertThat;

/** Cenários com requisições simultâneas (PostgreSQL real): cadastro de tenant e limites de plano. */
class ConcurrencyTest extends AbstractIntegrationTest {

    @Value("${local.server.port}")
    int port;

    @Test
    void concurrentRegistrationOfTheSameSlugLeavesTheWinnerIntact() throws Exception {
        ApiClient api = new ApiClient(port);
        String s = suffix();
        String slug = "race_" + s;

        List<Callable<HttpResponse<String>>> calls = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            String body = "{\"tenantName\":\"Race Inc\",\"slug\":\"" + slug + "\","
                    + "\"adminUsername\":\"admin_race_" + i + "_" + s + "\",\"adminPassword\":\"" + PASSWORD + "\"}";
            calls.add(() -> api.send("POST", "/api/auth/register-tenant", null, null, body));
        }
        List<HttpResponse<String>> responses = runTogether(calls);

        List<HttpResponse<String>> created = responses.stream().filter(r -> r.statusCode() == 201).toList();
        assertThat(created).as("exactly one registration wins").hasSize(1);
        assertThat(responses.stream().filter(r -> r.statusCode() == 409).count())
                .as("every loser gets 409, never a 5xx").isEqualTo(3);

        // os perdedores não podem ter apagado o schema do vencedor
        String token = field(created.get(0).body(), "accessToken");
        api.createProject(token, "sobreviveu");
    }

    @Test
    void projectLimitHoldsUnderConcurrentCreates() throws Exception {
        ApiClient api = new ApiClient(port);
        String s = suffix();
        ApiClient.Session session = api.registerTenant("limp_" + s, "admin_limp_" + s);

        int limit = Plan.FREE.maxProjects();
        List<Callable<HttpResponse<String>>> calls = new ArrayList<>();
        for (int i = 0; i < limit * 2; i++) {
            String body = "{\"name\":\"p" + i + "\"}";
            calls.add(() -> api.send("POST", "/api/projects", session.accessToken(), null, body));
        }
        List<HttpResponse<String>> responses = runTogether(calls);

        assertThat(responses.stream().filter(r -> r.statusCode() == 201).count()).isEqualTo(limit);
        assertThat(responses.stream().filter(r -> r.statusCode() == 402).count()).isEqualTo(limit);
    }

    @Test
    void userLimitHoldsUnderConcurrentCreates() throws Exception {
        ApiClient api = new ApiClient(port);
        String s = suffix();
        ApiClient.Session session = api.registerTenant("limu_" + s, "admin_limu_" + s);

        int free = Plan.FREE.maxUsers() - 1; // o admin do cadastro já ocupa uma vaga
        List<Callable<HttpResponse<String>>> calls = new ArrayList<>();
        for (int i = 0; i < free * 2; i++) {
            String body = "{\"username\":\"u" + i + "_" + s + "\",\"password\":\"" + PASSWORD + "\",\"role\":\"MEMBER\"}";
            calls.add(() -> api.send("POST", "/api/users", session.accessToken(), null, body));
        }
        List<HttpResponse<String>> responses = runTogether(calls);

        assertThat(responses.stream().filter(r -> r.statusCode() == 201).count()).isEqualTo(free);
        assertThat(responses.stream().filter(r -> r.statusCode() == 402).count()).isEqualTo(free);
    }

    /** Dispara todas as chamadas ao mesmo tempo (largada sincronizada). */
    private static List<HttpResponse<String>> runTogether(List<Callable<HttpResponse<String>>> calls) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(calls.size());
        try {
            CountDownLatch start = new CountDownLatch(1);
            List<Future<HttpResponse<String>>> futures = new ArrayList<>();
            for (Callable<HttpResponse<String>> call : calls) {
                futures.add(pool.submit(() -> {
                    start.await();
                    return call.call();
                }));
            }
            start.countDown();
            List<HttpResponse<String>> results = new ArrayList<>();
            for (Future<HttpResponse<String>> future : futures) {
                results.add(future.get());
            }
            return results;
        } finally {
            pool.shutdownNow();
        }
    }
}
