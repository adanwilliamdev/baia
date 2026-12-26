package com.portfolio.baia.security;

import com.portfolio.baia.user.User;
import com.portfolio.baia.user.UserRepository;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

/**
 * Autentica via "Authorization: Bearer <jwt>". Token ausente/inválido apenas deixa a requisição
 * anônima; o entry point (401) e as regras de autorização decidem o resto.
 * O token prova a identidade, mas papel e situação vêm do BANCO a cada requisição: assim um usuário
 * desativado, removido ou rebaixado perde o acesso na hora, sem esperar o token expirar.
 * Não é @Component de propósito: é registrado só na cadeia do Spring Security (SecurityConfig).
 */
@Slf4j
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private static final String BEARER = "Bearer ";

    private final JwtService jwtService;

    private final UserRepository userRepository;

    public JwtAuthenticationFilter(JwtService jwtService, UserRepository userRepository) {
        this.jwtService = jwtService;
        this.userRepository = userRepository;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String header = request.getHeader("Authorization");
        if (header != null && header.startsWith(BEARER)) {
            try {
                AuthenticatedUser claims = jwtService.parse(header.substring(BEARER.length()).trim());
                userRepository.findById(claims.userId())
                        .filter(User::isEnabled)
                        .ifPresent(account -> authenticate(request, claims, account));
            } catch (JwtException | IllegalArgumentException e) {
                log.debug("Rejected JWT: {}", e.getMessage());
                SecurityContextHolder.clearContext();
            }
        }
        chain.doFilter(request, response);
    }

    private static void authenticate(HttpServletRequest request, AuthenticatedUser claims, User account) {
        var user = new AuthenticatedUser(claims.userId(), claims.username(), account.getRole(),
                claims.tenantId(), claims.tenantSlug());
        var authentication = UsernamePasswordAuthenticationToken.authenticated(
                user, null, List.of(new SimpleGrantedAuthority("ROLE_" + user.role().name())));
        authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
        SecurityContextHolder.getContext().setAuthentication(authentication);
    }
}
