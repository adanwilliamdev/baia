package com.portfolio.baia;

import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;

/** Um único PostgreSQL real (Testcontainers) compartilhado por todos os testes de integração. */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "app.bootstrap.admin-username=root",
                "app.bootstrap.admin-password=root-password-123",
                // o segredo não tem mais valor padrão na aplicação
                "app.security.jwt.secret=integration-test-secret-integration-test-secret",
                // os testes criam dezenas de tenants/logins do mesmo IP; o filtro tem teste próprio
                "app.rate-limit.enabled=false"
        })
public abstract class AbstractIntegrationTest {

    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    static {
        POSTGRES.start();
    }

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }
}
