package com.portfolio.baia;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.TestPropertySource;

import static org.assertj.core.api.Assertions.assertThat;

@TestPropertySource(properties = "springdoc.api-docs.enabled=true")
class OpenApiTest extends AbstractIntegrationTest {

    @LocalServerPort
    int port;

    @Test
    void publishesTheApiDescription() throws Exception {
        var response = new ApiClient(port).send("GET", "/v3/api-docs", null, null, null);

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).contains("Baia API").contains("/api/projects");
    }
}
