package com.portfolio.baia.auth;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Remove refresh tokens expirados (os revogados ficam até expirar, para detectar reuso). */
@Slf4j
@Component
@RequiredArgsConstructor
public class RefreshTokenCleanup {

    private final RefreshTokenService refreshTokenService;

    @Scheduled(fixedDelayString = "PT1H", initialDelayString = "PT5M")
    public void purge() {
        int removed = refreshTokenService.purgeExpired();
        if (removed > 0) {
            log.info("Purged {} expired refresh token(s)", removed);
        }
    }
}
