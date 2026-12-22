package com.portfolio.baia.auth;

import com.portfolio.baia.common.ApiException;
import com.portfolio.baia.security.AuthenticatedUser;
import com.portfolio.baia.security.JwtService;
import com.portfolio.baia.tenant.Tenant;
import com.portfolio.baia.tenant.TenantDtos;
import com.portfolio.baia.tenant.TenantRepository;
import com.portfolio.baia.tenant.TenantService;
import com.portfolio.baia.user.User;
import com.portfolio.baia.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AuthService {

    private static final String INVALID_CREDENTIALS = "Invalid username or password";

    private final UserRepository userRepository;
    private final TenantRepository tenantRepository;
    private final TenantService tenantService;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final RefreshTokenService refreshTokenService;

    /** Hash bcrypt descartável (mesmo custo dos reais), criado uma vez sob demanda. */
    private volatile String dummyHash;

    private String dummyHash() {
        String hash = dummyHash;
        if (hash == null) {
            hash = passwordEncoder.encode(UUID.randomUUID().toString());
            dummyHash = hash;
        }
        return hash;
    }

    public AuthDtos.TokenResponse login(AuthDtos.LoginRequest request) {
        User user = userRepository.findByUsername(request.username()).orElse(null);
        if (user == null) {
            // gasta o mesmo tempo de um bcrypt real: o tempo de resposta não revela se o usuário existe
            passwordEncoder.matches(request.password(), dummyHash());
            throw ApiException.unauthorized(INVALID_CREDENTIALS);
        }
        if (!passwordEncoder.matches(request.password(), user.getPassword())) {
            throw ApiException.unauthorized(INVALID_CREDENTIALS);
        }
        Tenant tenant = requireActive(user);
        return token(user, tenant, refreshTokenService.issue(user.getId()));
    }

    public AuthDtos.TokenResponse registerTenant(TenantDtos.RegisterTenantRequest request) {
        TenantService.Registration registration = tenantService.register(request);
        return token(registration.admin(), registration.tenant(),
                refreshTokenService.issue(registration.admin().getId()));
    }

    /** Troca um refresh token válido por um novo par (rotação). Reavalia usuário e tenant. */
    public AuthDtos.TokenResponse refresh(AuthDtos.RefreshRequest request) {
        RefreshTokenService.Rotation rotation = refreshTokenService.rotate(request.refreshToken());
        User user = userRepository.findById(rotation.userId())
                .orElseThrow(() -> ApiException.unauthorized("Invalid or expired refresh token"));
        Tenant tenant = requireActive(user);
        return token(user, tenant, rotation.refreshToken());
    }

    public void logout(AuthDtos.RefreshRequest request) {
        refreshTokenService.revoke(request.refreshToken());
    }

    /** Troca a senha e derruba todas as sessões (refresh tokens) do usuário. */
    @Transactional
    public void changePassword(AuthenticatedUser actor, AuthDtos.ChangePasswordRequest request) {
        User user = userRepository.findById(actor.userId())
                .orElseThrow(() -> ApiException.notFound("User not found"));
        if (!passwordEncoder.matches(request.currentPassword(), user.getPassword())) {
            throw ApiException.badRequest("Current password is incorrect");
        }
        user.setPassword(passwordEncoder.encode(request.newPassword()));
        refreshTokenService.revokeAll(user.getId());
    }

    /** @return o tenant do usuário (null para PLATFORM_ADMIN) depois de validar usuário e tenant. */
    private Tenant requireActive(User user) {
        if (!user.isEnabled()) {
            throw ApiException.forbidden("User is disabled");
        }
        if (user.getTenantId() == null) {
            return null;
        }
        Tenant tenant = tenantRepository.findById(user.getTenantId())
                .orElseThrow(() -> ApiException.forbidden("Tenant not found"));
        if (!tenant.isActive()) {
            throw ApiException.forbidden("Tenant is disabled");
        }
        return tenant;
    }

    private AuthDtos.TokenResponse token(User user, Tenant tenant, String refreshToken) {
        return new AuthDtos.TokenResponse(
                jwtService.generate(user, tenant),
                refreshToken,
                "Bearer",
                jwtService.expiresInSeconds(),
                user.getRole(),
                tenant == null ? null : tenant.getSlug());
    }
}
