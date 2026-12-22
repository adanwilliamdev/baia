package com.portfolio.baia.security;

import com.portfolio.baia.user.Role;

import java.util.UUID;

/** Principal reconstruído a partir do JWT (sem consulta ao banco por requisição). */
public record AuthenticatedUser(UUID userId, String username, Role role, UUID tenantId, String tenantSlug) {
}
