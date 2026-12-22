package com.portfolio.baia.auth;

import com.portfolio.baia.security.AuthenticatedUser;
import com.portfolio.baia.tenant.TenantDtos;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;

    /** Público: cria um tenant novo + primeiro administrador e já devolve o token. */
    @PostMapping("/api/auth/register-tenant")
    @ResponseStatus(HttpStatus.CREATED)
    public AuthDtos.TokenResponse registerTenant(@Valid @RequestBody TenantDtos.RegisterTenantRequest request) {
        return authService.registerTenant(request);
    }

    @PostMapping("/api/auth/login")
    public AuthDtos.TokenResponse login(@Valid @RequestBody AuthDtos.LoginRequest request) {
        return authService.login(request);
    }

    /** Rotação: devolve novo access token + novo refresh token e invalida o apresentado. */
    @PostMapping("/api/auth/refresh")
    public AuthDtos.TokenResponse refresh(@Valid @RequestBody AuthDtos.RefreshRequest request) {
        return authService.refresh(request);
    }

    @PostMapping("/api/auth/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout(@Valid @RequestBody AuthDtos.RefreshRequest request) {
        authService.logout(request);
    }

    @PostMapping("/api/me/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void changePassword(@AuthenticationPrincipal AuthenticatedUser user,
                               @Valid @RequestBody AuthDtos.ChangePasswordRequest request) {
        authService.changePassword(user, request);
    }

    @GetMapping("/api/me")
    public AuthDtos.CurrentUserResponse me(@AuthenticationPrincipal AuthenticatedUser user) {
        return new AuthDtos.CurrentUserResponse(user.userId(), user.username(), user.role(), user.tenantSlug());
    }
}
