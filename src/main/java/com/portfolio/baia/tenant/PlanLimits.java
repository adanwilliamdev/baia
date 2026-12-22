package com.portfolio.baia.tenant;

import com.portfolio.baia.common.ApiException;
import org.springframework.stereotype.Component;

/** Aplica os limites do plano. Lança 402 quando o tenant já está no teto. */
@Component
public class PlanLimits {

    public void checkCanAddUser(Tenant tenant, long currentUsers) {
        if (!Plan.allowsOneMore(tenant.getPlan().maxUsers(), currentUsers)) {
            throw ApiException.planLimit("User limit of plan " + tenant.getPlan()
                    + " reached (" + tenant.getPlan().maxUsers() + ")");
        }
    }

    public void checkCanAddProject(Tenant tenant, long currentProjects) {
        if (!Plan.allowsOneMore(tenant.getPlan().maxProjects(), currentProjects)) {
            throw ApiException.planLimit("Project limit of plan " + tenant.getPlan()
                    + " reached (" + tenant.getPlan().maxProjects() + ")");
        }
    }
}
