package com.portfolio.baia.tenant;

import com.portfolio.baia.common.MaxUtf8Bytes;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.UUID;

public final class TenantDtos {

    private TenantDtos() {
    }

    public record RegisterTenantRequest(
            @NotBlank @Size(max = 255) String tenantName,
            @NotBlank @Pattern(regexp = TenantSchemas.SLUG_REGEX,
                    message = "must start with a letter and contain only a-z, 0-9 and _ (3-41 chars)") String slug,
            @NotBlank @Size(min = 3, max = 100) String adminUsername,
            @NotBlank @Size(min = 8, max = 72) @MaxUtf8Bytes(72) String adminPassword) {
    }

    public record TenantResponse(UUID id, String name, String slug, boolean active, Instant createdAt, Plan plan) {
        public static TenantResponse from(Tenant t) {
            return new TenantResponse(t.getId(), t.getName(), t.getSlug(), t.isActive(), t.getCreatedAt(), t.getPlan());
        }
    }

    public record UpdateTenantStatusRequest(@NotNull Boolean active) {
    }

    public record UpdateTenantPlanRequest(@NotNull Plan plan) {
    }

    /** limit = -1 significa ilimitado. */
    public record UsageItem(long used, int limit) {
    }

    public record TenantUsageResponse(String name, String slug, Plan plan, UsageItem users, UsageItem projects) {
    }
}
