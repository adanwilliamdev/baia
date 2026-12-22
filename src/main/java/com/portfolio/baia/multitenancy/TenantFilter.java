package com.portfolio.baia.multitenancy;

import com.portfolio.baia.security.AuthenticatedUser;
import com.portfolio.baia.tenant.Tenant;
import com.portfolio.baia.tenant.TenantDirectory;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Optional;

/**
 * Define o tenant da requisição A PARTIR DO USUÁRIO AUTENTICADO (claim do JWT), nunca só do header:
 * confiar cegamente em X-Tenant-ID permitiria a qualquer usuário ler dados de outro tenant.
 *
 * <ul>
 *   <li>Usuário de tenant: o tenant é o do token. Se X-Tenant-ID vier e divergir, responde 403.</li>
 *   <li>PLATFORM_ADMIN: pode "entrar" em um tenant enviando X-Tenant-ID (slug).</li>
 *   <li>Tenant desativado: 403 (vale também para tokens ainda não expirados).</li>
 * </ul>
 * Roda depois do JwtAuthenticationFilter (ver SecurityConfig); por isso não é @Component.
 */
public class TenantFilter extends OncePerRequestFilter {

    public static final String TENANT_HEADER = "X-Tenant-ID";
    public static final String MDC_TENANT = "tenant";
    public static final String MDC_USER = "user";

    private final TenantDirectory tenantDirectory;

    public TenantFilter(TenantDirectory tenantDirectory) {
        this.tenantDirectory = tenantDirectory;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        try {
            Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
            if (authentication != null && authentication.getPrincipal() instanceof AuthenticatedUser user) {
                MDC.put(MDC_USER, user.userId().toString());
                String header = request.getHeader(TENANT_HEADER);
                header = (header == null || header.isBlank()) ? null : header.trim();

                String slug = user.tenantSlug();
                if (slug == null) {
                    slug = header; // platform admin escolhe o tenant
                } else if (header != null && !header.equals(slug)) {
                    reject(response, HttpStatus.FORBIDDEN, "X-Tenant-ID does not match the authenticated tenant");
                    return;
                }

                if (slug != null) {
                    Optional<Tenant> tenant = tenantDirectory.findBySlug(slug);
                    if (tenant.isEmpty()) {
                        reject(response, HttpStatus.NOT_FOUND, "Tenant not found");
                        return;
                    }
                    if (!tenant.get().isActive()) {
                        reject(response, HttpStatus.FORBIDDEN, "Tenant is disabled");
                        return;
                    }
                    TenantContext.setTenantId(tenant.get().getSchemaName());
                    MDC.put(MDC_TENANT, tenant.get().getSlug());
                }
            }
            filterChain.doFilter(request, response);
        } finally {
            TenantContext.clear();
            MDC.remove(MDC_TENANT);
            MDC.remove(MDC_USER);
        }
    }

    private static void reject(HttpServletResponse response, HttpStatus status, String detail) throws IOException {
        response.setStatus(status.value());
        response.setContentType("application/problem+json");
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.getWriter().write("{\"title\":\"" + status.getReasonPhrase() + "\",\"status\":" + status.value()
                + ",\"detail\":\"" + detail + "\"}");
    }
}
