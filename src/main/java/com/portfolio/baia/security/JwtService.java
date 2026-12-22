package com.portfolio.baia.security;

import com.portfolio.baia.tenant.Tenant;
import com.portfolio.baia.user.Role;
import com.portfolio.baia.user.User;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;

@Service
public class JwtService {

    private static final String ISSUER = "baia";
    private static final String CLAIM_USERNAME = "username";
    private static final String CLAIM_ROLE = "role";
    private static final String CLAIM_TENANT_ID = "tenant_id";
    private static final String CLAIM_TENANT_SLUG = "tenant";

    private final SecretKey key;
    private final Duration expiration;

    public JwtService(JwtProperties properties) {
        byte[] secret = properties.secret() == null ? new byte[0] : properties.secret().getBytes(StandardCharsets.UTF_8);
        if (secret.length < 32) {
            throw new IllegalStateException(
                    "app.security.jwt.secret must have at least 32 bytes (HS256). Set the JWT_SECRET environment variable.");
        }
        this.key = Keys.hmacShaKeyFor(secret);
        this.expiration = properties.expiration();
    }

    /** @param tenant null para PLATFORM_ADMIN */
    public String generate(User user, Tenant tenant) {
        Instant now = Instant.now();
        var builder = Jwts.builder()
                .issuer(ISSUER)
                .subject(user.getId().toString())
                .claim(CLAIM_USERNAME, user.getUsername())
                .claim(CLAIM_ROLE, user.getRole().name())
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plus(expiration)));
        if (tenant != null) {
            builder.claim(CLAIM_TENANT_ID, tenant.getId().toString())
                    .claim(CLAIM_TENANT_SLUG, tenant.getSlug());
        }
        return builder.signWith(key).compact();
    }

    /** @throws JwtException token inválido, expirado ou adulterado */
    public AuthenticatedUser parse(String token) {
        Claims claims = Jwts.parser().verifyWith(key).requireIssuer(ISSUER).build().parseSignedClaims(token).getPayload();
        try {
            String tenantId = claims.get(CLAIM_TENANT_ID, String.class);
            return new AuthenticatedUser(
                    UUID.fromString(claims.getSubject()),
                    claims.get(CLAIM_USERNAME, String.class),
                    Role.valueOf(claims.get(CLAIM_ROLE, String.class)),
                    tenantId == null ? null : UUID.fromString(tenantId),
                    claims.get(CLAIM_TENANT_SLUG, String.class));
        } catch (IllegalArgumentException | NullPointerException e) {
            throw new JwtException("Malformed token claims", e);
        }
    }

    public long expiresInSeconds() {
        return expiration.toSeconds();
    }
}
