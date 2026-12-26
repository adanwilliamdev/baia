package com.portfolio.baia.security;

import com.portfolio.baia.user.Role;

import java.util.UUID;

/** Principal da requisição: identidade e tenant vêm do JWT; o papel vem do banco. */
public record AuthenticatedUser(UUID userId, String username, Role role, UUID tenantId, String tenantSlug) {
}
