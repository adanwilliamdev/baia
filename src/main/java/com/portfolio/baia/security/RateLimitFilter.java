package com.portfolio.baia.security;

import org.springframework.web.util.UriUtils;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.TimeUnit;
import java.util.function.LongSupplier;

/**
 * Limite de requisições por IP (janela fixa) para login, refresh e cadastro de tenant: frear
 * força bruta de senhas e a criação em massa de schemas.
 *
 * <p>Os contadores ficam em memória, POR INSTÂNCIA: com N réplicas o limite efetivo é N vezes
 * maior. Para um limite global use um contador compartilhado (Redis) ou o API gateway. O IP vem
 * de {@code getRemoteAddr()}; atrás de um proxy configure {@code server.forward-headers-strategy=native}.
 */
@Component
public class RateLimitFilter extends OncePerRequestFilter {

    private static final int MAX_TRACKED_KEYS = 100_000;

    private record Window(long startNanos, long lengthNanos, int count) {
    }

    private record Rule(String name, int limit, Duration window) {
    }

    private final RateLimitProperties properties;
    private final LongSupplier clock;
    private final ConcurrentMap<String, Window> windows = new ConcurrentHashMap<>();

    @Autowired
    public RateLimitFilter(RateLimitProperties properties) {
        this(properties, System::nanoTime);
    }

    /** Relógio injetável para os testes. */
    public RateLimitFilter(RateLimitProperties properties, LongSupplier clock) {
        this.properties = properties;
        this.clock = clock;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Rule rule = properties.enabled() ? ruleFor(request) : null;
        if (rule == null || rule.limit() <= 0) {
            chain.doFilter(request, response);
            return;
        }

        long now = clock.getAsLong();
        evictIfTooBig(now);
        long length = rule.window().toNanos();
        Window window = windows.compute(rule.name() + ":" + request.getRemoteAddr(),
                (key, current) -> current == null || now - current.startNanos() >= current.lengthNanos()
                        ? new Window(now, length, 1)
                        : new Window(current.startNanos(), current.lengthNanos(), current.count() + 1));

        if (window.count() > rule.limit()) {
            long retryAfter = Math.max(1,
                    TimeUnit.NANOSECONDS.toSeconds(window.lengthNanos() - (now - window.startNanos())) + 1);
            response.setStatus(429);
            response.setHeader("Retry-After", Long.toString(retryAfter));
            response.setContentType("application/problem+json");
            response.setCharacterEncoding(StandardCharsets.UTF_8.name());
            response.getWriter().write("{\"title\":\"Too Many Requests\",\"status\":429,"
                    + "\"detail\":\"Too many requests, retry later\"}");
            return;
        }
        chain.doFilter(request, response);
    }

    private Rule ruleFor(HttpServletRequest request) {
        if (!"POST".equals(request.getMethod())) {
            return null;
        }
        // compara o caminho DECODIFICADO (o mesmo que o MVC roteia): "/api/auth/%6Cogin" também é login
        String path = UriUtils.decode(request.getRequestURI(), StandardCharsets.UTF_8)
                .substring(UriUtils.decode(request.getContextPath(), StandardCharsets.UTF_8).length());
        return switch (path) {
            case "/api/auth/login" -> new Rule("login", properties.loginPerMinute(), Duration.ofMinutes(1));
            case "/api/auth/refresh" -> new Rule("refresh", properties.refreshPerMinute(), Duration.ofMinutes(1));
            case "/api/auth/register-tenant" ->
                    new Rule("register", properties.registerPerHour(), Duration.ofHours(1));
            default -> null;
        };
    }

    /** Evita crescimento sem limite do mapa (ex.: ataque vindo de muitos IPs). */
    private void evictIfTooBig(long now) {
        if (windows.size() < MAX_TRACKED_KEYS) {
            return;
        }
        windows.entrySet().removeIf(e -> now - e.getValue().startNanos() >= e.getValue().lengthNanos());
        if (windows.size() >= MAX_TRACKED_KEYS) {
            windows.clear(); // último recurso: prefere perder os contadores a estourar a memória
        }
    }
}
