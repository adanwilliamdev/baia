package com.portfolio.baia.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Documentação em /swagger-ui.html; o botão "Authorize" recebe o access token. */
@Configuration
public class OpenApiConfig {

    @Bean
    OpenAPI baiaOpenApi() {
        return new OpenAPI()
                .info(new Info().title("Baia API").version("v1")
                        .description("API multi-tenant de projetos e tarefas."))
                .components(new Components().addSecuritySchemes("bearer",
                        new SecurityScheme().type(SecurityScheme.Type.HTTP).scheme("bearer").bearerFormat("JWT")))
                .addSecurityItem(new SecurityRequirement().addList("bearer"));
    }
}
