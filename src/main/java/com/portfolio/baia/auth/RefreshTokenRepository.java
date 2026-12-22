package com.portfolio.baia.auth;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface RefreshTokenRepository extends JpaRepository<RefreshToken, UUID> {

    Optional<RefreshToken> findByTokenHash(String tokenHash);

    /**
     * Consumo ATÔMICO: só revoga se o token ainda estiver válido. Duas requisições simultâneas com o
     * mesmo token não conseguem ambas rotacioná-lo (uma recebe 0 linhas afetadas).
     */
    @Modifying
    @Query("""
            update RefreshToken t set t.revokedAt = :now, t.rotated = true
            where t.tokenHash = :hash and t.revokedAt is null and t.expiresAt > :now
            """)
    int consume(@Param("hash") String hash, @Param("now") Instant now);

    /** Logout: revoga sem marcar como rotacionado. */
    @Modifying
    @Query("update RefreshToken t set t.revokedAt = :now where t.tokenHash = :hash and t.revokedAt is null")
    int revoke(@Param("hash") String hash, @Param("now") Instant now);

    @Modifying
    @Query("update RefreshToken t set t.revokedAt = :now where t.userId = :userId and t.revokedAt is null")
    int revokeAllByUserId(@Param("userId") UUID userId, @Param("now") Instant now);

    @Modifying
    @Query("delete from RefreshToken t where t.expiresAt < :cutoff")
    int deleteExpired(@Param("cutoff") Instant cutoff);
}
