package com.portfolio.baia.user;

import com.portfolio.baia.task.TaskRepository;
import java.time.Instant;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import com.portfolio.baia.audit.AuditAction;
import com.portfolio.baia.audit.AuditService;
import com.portfolio.baia.auth.RefreshTokenService;
import com.portfolio.baia.common.ApiException;
import com.portfolio.baia.security.AuthenticatedUser;
import com.portfolio.baia.tenant.PlanLimits;
import com.portfolio.baia.tenant.Tenant;
import com.portfolio.baia.tenant.TenantRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/** Gestão de usuários DENTRO do tenant do administrador autenticado. */
@Service
@RequiredArgsConstructor
public class UserService {

    private static final String ENTITY = "USER";

    private final UserRepository userRepository;
    private final TenantRepository tenantRepository;
    private final PasswordEncoder passwordEncoder;
    private final PlanLimits planLimits;
    private final RefreshTokenService refreshTokenService;
    private final AuditService auditService;
    private final TaskRepository taskRepository;

    @Transactional
    public User create(AuthenticatedUser actor, UserDtos.CreateUserRequest request) {
        Role role = request.role() == null ? Role.MEMBER : request.role();
        if (role == Role.PLATFORM_ADMIN) {
            throw ApiException.badRequest("Role not allowed: " + role);
        }
        if (userRepository.existsByUsername(request.username())) {
            throw ApiException.conflict("Username already in use");
        }
        UUID tenantId = requireTenantId(actor);
        // trava o tenant: duas criações simultâneas não passam juntas pelo limite do plano
        Tenant tenant = tenantRepository.findByIdForUpdate(tenantId)
                .orElseThrow(() -> ApiException.notFound("Tenant not found"));
        requireActiveAdmin(actor, tenantId);
        planLimits.checkCanAddUser(tenant, userRepository.countByTenantId(tenantId));

        User user = new User();
        user.setUsername(request.username());
        user.setPassword(passwordEncoder.encode(request.password()));
        user.setRole(role);
        user.setTenantId(tenantId);
        user = userRepository.save(user);
        auditService.record(actor, AuditAction.CREATE, ENTITY, user.getId(),
                user.getUsername() + " (" + user.getRole() + ")");
        return user;
    }

    @Transactional(readOnly = true)
    public Page<User> list(AuthenticatedUser actor, Pageable pageable) {
        return userRepository.findAllByTenantId(requireTenantId(actor), pageable);
    }

    @Transactional(readOnly = true)
    public long count(UUID tenantId) {
        return userRepository.countByTenantId(tenantId);
    }

    /** Muda papel e/ou habilitação. Desabilitar derruba os refresh tokens do usuário. */
    @Transactional
    public User update(AuthenticatedUser actor, UUID userId, UserDtos.UpdateUserRequest request) {
        if (actor.userId().equals(userId)) {
            throw ApiException.badRequest("You cannot change your own role or status");
        }
        if (request.role() == Role.PLATFORM_ADMIN) {
            throw ApiException.badRequest("Role not allowed: " + request.role());
        }
        User user = userRepository.findByIdAndTenantId(userId, lockAsAdmin(actor))
                .orElseThrow(() -> ApiException.notFound("User not found"));

        StringBuilder changes = new StringBuilder(user.getUsername());
        if (request.role() != null && request.role() != user.getRole()) {
            changes.append(": role ").append(user.getRole()).append(" -> ").append(request.role());
            user.setRole(request.role());
        }
        if (request.enabled() != null && request.enabled() != user.isEnabled()) {
            changes.append(": enabled ").append(user.isEnabled()).append(" -> ").append(request.enabled());
            user.setEnabled(request.enabled());
            if (!request.enabled()) {
                refreshTokenService.revokeAll(user.getId());
            }
        }
        auditService.record(actor, AuditAction.UPDATE, ENTITY, user.getId(), changes.toString());
        return user;
    }

    @Transactional
    public void delete(AuthenticatedUser actor, UUID userId) {
        if (actor.userId().equals(userId)) {
            throw ApiException.badRequest("You cannot delete your own account");
        }
        User user = userRepository.findByIdAndTenantId(userId, lockAsAdmin(actor))
                .orElseThrow(() -> ApiException.notFound("User not found"));
        taskRepository.unassign(userId, Instant.now());
        userRepository.delete(user);
        auditService.record(actor, AuditAction.DELETE, ENTITY, userId, user.getUsername());
    }

    /**
     * Trava o tenant e só então confere o autor. Sem a trava, dois administradores rebaixando um ao
     * outro ao mesmo tempo passariam os dois e a organização ficaria sem nenhum.
     */
    private UUID lockAsAdmin(AuthenticatedUser actor) {
        UUID tenantId = requireTenantId(actor);
        tenantRepository.findByIdForUpdate(tenantId)
                .orElseThrow(() -> ApiException.notFound("Tenant not found"));
        requireActiveAdmin(actor, tenantId);
        return tenantId;
    }

    private void requireActiveAdmin(AuthenticatedUser actor, UUID tenantId) {
        userRepository.findByIdAndTenantId(actor.userId(), tenantId)
                .filter(u -> u.isEnabled() && u.getRole() == Role.TENANT_ADMIN)
                .orElseThrow(() -> ApiException.forbidden("Administrator access was revoked"));
    }

    private static UUID requireTenantId(AuthenticatedUser actor) {
        if (actor.tenantId() == null) {
            throw ApiException.forbidden("Operation requires a tenant user");
        }
        return actor.tenantId();
    }
}
