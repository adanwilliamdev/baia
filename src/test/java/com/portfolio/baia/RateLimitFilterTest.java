package com.portfolio.baia;

import com.portfolio.baia.security.RateLimitFilter;
import com.portfolio.baia.security.RateLimitProperties;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;

/** Teste unitário do filtro: sem Spring, sem Docker, com relógio controlado. */
class RateLimitFilterTest {

    private final AtomicLong clock = new AtomicLong(TimeUnit.HOURS.toNanos(1));

    private RateLimitFilter filter(boolean enabled) {
        return new RateLimitFilter(new RateLimitProperties(enabled, 3, 30, 2), clock::get);
    }

    private int call(RateLimitFilter filter, String method, String uri, String ip) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest(method, uri);
        request.setRemoteAddr(ip);
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request, response, new MockFilterChain());
        return response.getStatus();
    }

    @Test
    void blocksLoginAfterTheLimitWithRetryAfter() throws Exception {
        RateLimitFilter filter = filter(true);
        for (int i = 0; i < 3; i++) {
            assertThat(call(filter, "POST", "/api/auth/login", "10.0.0.1")).isEqualTo(200);
        }

        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/auth/login");
        request.setRemoteAddr("10.0.0.1");
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request, response, new MockFilterChain());

        assertThat(response.getStatus()).isEqualTo(429);
        assertThat(response.getHeader("Retry-After")).isNotNull();
        assertThat(response.getContentType()).startsWith("application/problem+json");
    }

    @Test
    void limitIsPerIpAndPerEndpoint() throws Exception {
        RateLimitFilter filter = filter(true);
        for (int i = 0; i < 4; i++) {
            call(filter, "POST", "/api/auth/login", "10.0.0.1");
        }
        assertThat(call(filter, "POST", "/api/auth/login", "10.0.0.1")).isEqualTo(429);
        assertThat(call(filter, "POST", "/api/auth/login", "10.0.0.2")).isEqualTo(200);
        assertThat(call(filter, "POST", "/api/auth/refresh", "10.0.0.1")).isEqualTo(200);
    }

    @Test
    void registerTenantHasItsOwnHourlyLimit() throws Exception {
        RateLimitFilter filter = filter(true);
        assertThat(call(filter, "POST", "/api/auth/register-tenant", "10.0.0.1")).isEqualTo(200);
        assertThat(call(filter, "POST", "/api/auth/register-tenant", "10.0.0.1")).isEqualTo(200);
        assertThat(call(filter, "POST", "/api/auth/register-tenant", "10.0.0.1")).isEqualTo(429);

        clock.addAndGet(TimeUnit.MINUTES.toNanos(59));
        assertThat(call(filter, "POST", "/api/auth/register-tenant", "10.0.0.1")).isEqualTo(429);
        clock.addAndGet(TimeUnit.MINUTES.toNanos(2));
        assertThat(call(filter, "POST", "/api/auth/register-tenant", "10.0.0.1")).isEqualTo(200);
    }

    @Test
    void windowResetsAfterAMinute() throws Exception {
        RateLimitFilter filter = filter(true);
        for (int i = 0; i < 4; i++) {
            call(filter, "POST", "/api/auth/login", "10.0.0.1");
        }
        assertThat(call(filter, "POST", "/api/auth/login", "10.0.0.1")).isEqualTo(429);

        clock.addAndGet(TimeUnit.SECONDS.toNanos(61));
        assertThat(call(filter, "POST", "/api/auth/login", "10.0.0.1")).isEqualTo(200);
    }

    @Test
    void otherRequestsAndDisabledFilterAreNeverLimited() throws Exception {
        RateLimitFilter enabled = filter(true);
        for (int i = 0; i < 20; i++) {
            assertThat(call(enabled, "GET", "/api/auth/login", "10.0.0.1")).isEqualTo(200);
            assertThat(call(enabled, "POST", "/api/projects", "10.0.0.1")).isEqualTo(200);
        }

        RateLimitFilter disabled = filter(false);
        for (int i = 0; i < 20; i++) {
            assertThat(call(disabled, "POST", "/api/auth/login", "10.0.0.1")).isEqualTo(200);
        }
    }

    @Test
    void percentEncodedPathCountsAsLogin() throws Exception {
        RateLimitFilter filter = filter(true);
        for (int i = 0; i < 3; i++) {
            call(filter, "POST", "/api/auth/login", "10.0.0.9");
        }
        assertThat(call(filter, "POST", "/api/auth/%6Cogin", "10.0.0.9")).isEqualTo(429);
    }
}
