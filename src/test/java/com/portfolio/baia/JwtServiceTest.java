package com.portfolio.baia;

import com.portfolio.baia.security.AuthenticatedUser;
import com.portfolio.baia.security.JwtProperties;
import com.portfolio.baia.security.JwtService;
import com.portfolio.baia.tenant.Tenant;
import com.portfolio.baia.user.Role;
import com.portfolio.baia.user.User;
import io.jsonwebtoken.JwtException;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Teste unitário: não precisa de Spring nem de Docker. */
class JwtServiceTest {

    private static final String SECRET = "unit-test-secret-unit-test-secret-1234";

    private final JwtService service = new JwtService(new JwtProperties(SECRET, Duration.ofMinutes(5)));

    @Test
    void roundTripKeepsIdentityRoleAndTenant() {
        User user = new User();
        user.setId(UUID.randomUUID());
        user.setUsername("maria");
        user.setRole(Role.TENANT_ADMIN);
        Tenant tenant = new Tenant();
        tenant.setId(UUID.randomUUID());
        tenant.setSlug("acme");

        AuthenticatedUser parsed = service.parse(service.generate(user, tenant));

        assertThat(parsed.userId()).isEqualTo(user.getId());
        assertThat(parsed.username()).isEqualTo("maria");
        assertThat(parsed.role()).isEqualTo(Role.TENANT_ADMIN);
        assertThat(parsed.tenantId()).isEqualTo(tenant.getId());
        assertThat(parsed.tenantSlug()).isEqualTo("acme");
    }

    @Test
    void platformAdminTokenHasNoTenant() {
        User user = new User();
        user.setId(UUID.randomUUID());
        user.setUsername("root");
        user.setRole(Role.PLATFORM_ADMIN);

        AuthenticatedUser parsed = service.parse(service.generate(user, null));

        assertThat(parsed.tenantId()).isNull();
        assertThat(parsed.tenantSlug()).isNull();
    }

    @Test
    void tamperedOrForeignTokensAreRejected() {
        User user = new User();
        user.setId(UUID.randomUUID());
        user.setUsername("maria");
        user.setRole(Role.MEMBER);
        String token = service.generate(user, null);

        JwtService other = new JwtService(new JwtProperties("another-secret-another-secret-123456", Duration.ofMinutes(5)));

        assertThatThrownBy(() -> other.parse(token)).isInstanceOf(JwtException.class);
        assertThatThrownBy(() -> service.parse(token + "x")).isInstanceOf(JwtException.class);
    }

    @Test
    void shortSecretFailsFast() {
        assertThatThrownBy(() -> new JwtService(new JwtProperties("short", Duration.ofMinutes(1))))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void tokenFromAnotherIssuerIsRejectedEvenWithTheSameKey() {
        String foreign = io.jsonwebtoken.Jwts.builder()
                .issuer("someone-else")
                .subject(UUID.randomUUID().toString())
                .claim("username", "maria")
                .claim("role", "MEMBER")
                .expiration(java.util.Date.from(java.time.Instant.now().plusSeconds(60)))
                .signWith(io.jsonwebtoken.security.Keys.hmacShaKeyFor(
                        SECRET.getBytes(java.nio.charset.StandardCharsets.UTF_8)))
                .compact();

        assertThatThrownBy(() -> service.parse(foreign)).isInstanceOf(JwtException.class);
    }
}
