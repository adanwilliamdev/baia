package com.portfolio.baia.security;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/** Limites por IP nos endpoints públicos de autenticação. Valor 0 desliga o limite daquela regra. */
@ConfigurationProperties(prefix = "app.rate-limit")
public record RateLimitProperties(
        @DefaultValue("true") boolean enabled,
        @DefaultValue("10") int loginPerMinute,
        @DefaultValue("30") int refreshPerMinute,
        @DefaultValue("5") int registerPerHour) {
}
