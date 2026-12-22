package com.portfolio.baia.audit;

import com.portfolio.baia.common.PageResponse;
import com.portfolio.baia.common.Paging;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.UUID;

@RestController
@RequestMapping("/api/audit")
@PreAuthorize("hasAnyRole('TENANT_ADMIN','PLATFORM_ADMIN')")
@RequiredArgsConstructor
public class AuditController {

    public record AuditEventResponse(UUID id, UUID actorId, String actorUsername, AuditAction action,
                                     String entityType, UUID entityId, String details, Instant createdAt) {
        static AuditEventResponse from(AuditEvent e) {
            return new AuditEventResponse(e.getId(), e.getActorId(), e.getActorUsername(), e.getAction(),
                    e.getEntityType(), e.getEntityId(), e.getDetails(), e.getCreatedAt());
        }
    }

    private final AuditService auditService;

    /** entityType: PROJECT, TASK ou USER. */
    @GetMapping
    public PageResponse<AuditEventResponse> list(@RequestParam(required = false) String entityType,
                                                 @RequestParam(defaultValue = "0") int page,
                                                 @RequestParam(defaultValue = "20") int size) {
        var pageable = Paging.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));
        return PageResponse.from(auditService.list(entityType, pageable), AuditEventResponse::from);
    }
}
