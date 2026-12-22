package com.portfolio.baia.tenant;

import com.portfolio.baia.security.AuthenticatedUser;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/** Operação da plataforma (protegido por ROLE_PLATFORM_ADMIN no SecurityConfig). */
@RestController
@RequestMapping("/api/admin/tenants")
@RequiredArgsConstructor
public class AdminTenantController {

    private final TenantService tenantService;

    @GetMapping
    public List<TenantDtos.TenantResponse> list() {
        return tenantService.listAll().stream().map(TenantDtos.TenantResponse::from).toList();
    }

    @PatchMapping("/{id}/status")
    public TenantDtos.TenantResponse updateStatus(@AuthenticationPrincipal AuthenticatedUser actor,
                                                  @PathVariable UUID id,
                                                  @Valid @RequestBody TenantDtos.UpdateTenantStatusRequest request) {
        return TenantDtos.TenantResponse.from(tenantService.setActive(actor, id, request.active()));
    }

    @PatchMapping("/{id}/plan")
    public TenantDtos.TenantResponse updatePlan(@AuthenticationPrincipal AuthenticatedUser actor,
                                                @PathVariable UUID id,
                                                @Valid @RequestBody TenantDtos.UpdateTenantPlanRequest request) {
        return TenantDtos.TenantResponse.from(tenantService.setPlan(actor, id, request.plan()));
    }
}
