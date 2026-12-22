package com.portfolio.baia.tenant;

import com.portfolio.baia.project.ProjectService;
import com.portfolio.baia.user.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Plano atual do tenant e consumo em relação aos limites (usuário do tenant, ou admin + X-Tenant-ID). */
@RestController
@RequestMapping("/api/tenant")
@RequiredArgsConstructor
public class TenantUsageController {

    private final CurrentTenant currentTenant;
    private final UserService userService;
    private final ProjectService projectService;

    @GetMapping
    public TenantDtos.TenantUsageResponse usage() {
        Tenant tenant = currentTenant.require();
        Plan plan = tenant.getPlan();
        return new TenantDtos.TenantUsageResponse(
                tenant.getName(),
                tenant.getSlug(),
                plan,
                new TenantDtos.UsageItem(userService.count(tenant.getId()), plan.maxUsers()),
                new TenantDtos.UsageItem(projectService.count(), plan.maxProjects()));
    }
}
