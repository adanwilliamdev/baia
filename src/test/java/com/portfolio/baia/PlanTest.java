package com.portfolio.baia;

import com.portfolio.baia.common.ApiException;
import com.portfolio.baia.tenant.Plan;
import com.portfolio.baia.tenant.PlanLimits;
import com.portfolio.baia.tenant.Tenant;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Unitário: sem Spring nem Docker. */
class PlanTest {

    private final PlanLimits limits = new PlanLimits();

    private static Tenant tenantOn(Plan plan) {
        Tenant tenant = new Tenant();
        tenant.setPlan(plan);
        return tenant;
    }

    @Test
    void allowsOneMoreOnlyBelowTheLimit() {
        assertThat(Plan.allowsOneMore(3, 2)).isTrue();
        assertThat(Plan.allowsOneMore(3, 3)).isFalse();
        assertThat(Plan.allowsOneMore(Plan.UNLIMITED, 1_000_000)).isTrue();
    }

    @Test
    void freePlanBlocksProjectsAtTheLimitWith402() {
        Tenant free = tenantOn(Plan.FREE);
        assertThatCode(() -> limits.checkCanAddProject(free, Plan.FREE.maxProjects() - 1)).doesNotThrowAnyException();
        assertThatThrownBy(() -> limits.checkCanAddProject(free, Plan.FREE.maxProjects()))
                .isInstanceOfSatisfying(ApiException.class,
                        e -> assertThat(e.getStatus()).isEqualTo(HttpStatus.PAYMENT_REQUIRED));
    }

    @Test
    void freePlanBlocksUsersAtTheLimit() {
        assertThatThrownBy(() -> limits.checkCanAddUser(tenantOn(Plan.FREE), Plan.FREE.maxUsers()))
                .isInstanceOf(ApiException.class);
    }

    @Test
    void enterpriseIsUnlimited() {
        Tenant enterprise = tenantOn(Plan.ENTERPRISE);
        assertThatCode(() -> {
            limits.checkCanAddUser(enterprise, 10_000);
            limits.checkCanAddProject(enterprise, 10_000);
        }).doesNotThrowAnyException();
    }
}
