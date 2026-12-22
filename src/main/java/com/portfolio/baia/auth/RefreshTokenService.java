package com.portfolio.baia.auth;

import com.portfolio.baia.common.ApiException;
import com.portfolio.baia.security.RefreshTokenProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.UUID;

/**
 * Refresh tokens opacos com rotação a cada uso. Se um token JÁ USADO for apresentado de novo
 * (sinal clássico de roubo), todas as sessões do usuário são revogadas.
 */
@Service
@RequiredArgsConstructor
public class RefreshTokenService {

    private static final String INVALID = "Invalid or expired refresh token";
    private static final SecureRandom RANDOM = new SecureRandom();

    public record Rotation(UUID userId, String refreshToken) {
    }

    private final RefreshTokenRepository repository;
    private final RefreshTokenProperties properties;

    /** @return o valor BRUTO do token (só é devolvido aqui, uma vez). */
    @Transactional
    public String issue(UUID userId) {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        String raw = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);

        RefreshToken token = new RefreshToken();
        token.setUserId(userId);
        token.setTokenHash(hash(raw));
        token.setExpiresAt(Instant.now().plus(properties.expiration()));
        repository.save(token);
        return raw;
    }

    /**
     * Consome o token apresentado e emite um novo. {@code noRollbackFor}: a revogação em massa por
     * reuso precisa ser confirmada mesmo que a requisição termine em 401.
     */
    @Transactional(noRollbackFor = ApiException.class)
    public Rotation rotate(String rawToken) {
        String hash = hash(rawToken);
        Instant now = Instant.now();

        if (repository.consume(hash, now) == 1) {
            RefreshToken used = repository.findByTokenHash(hash)
                    .orElseThrow(() -> ApiException.unauthorized(INVALID));
            return new Rotation(used.getUserId(), issue(used.getUserId()));
        }

        repository.findByTokenHash(hash).ifPresent(existing -> {
            if (existing.isRotated()) {
                repository.revokeAllByUserId(existing.getUserId(), now);
            }
        });
        throw ApiException.unauthorized(INVALID);
    }

    /** Idempotente: token desconhecido ou já revogado não é erro. */
    @Transactional
    public void revoke(String rawToken) {
        repository.revoke(hash(rawToken), Instant.now());
    }

    @Transactional
    public void revokeAll(UUID userId) {
        repository.revokeAllByUserId(userId, Instant.now());
    }

    @Transactional
    public int purgeExpired() {
        return repository.deleteExpired(Instant.now());
    }

    static String hash(String raw) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(raw.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 not available", e);
        }
    }
}
