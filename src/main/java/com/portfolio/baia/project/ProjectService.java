package com.portfolio.baia.project;

import com.portfolio.baia.audit.AuditAction;
import com.portfolio.baia.audit.AuditService;
import com.portfolio.baia.common.ApiException;
import com.portfolio.baia.multitenancy.TenantContext;
import com.portfolio.baia.security.AuthenticatedUser;
import com.portfolio.baia.tenant.CurrentTenant;
import com.portfolio.baia.tenant.PlanLimits;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
@RequiredArgsConstructor
public class ProjectService {

    private static final String ENTITY = "PROJECT";

    private final ProjectRepository projectRepository;
    private final CurrentTenant currentTenant;
    private final PlanLimits planLimits;
    private final AuditService auditService;

    @Transactional(readOnly = true)
    public Page<Project> list(ProjectStatus status, Pageable pageable) {
        TenantContext.requireTenantId();
        return status == null
                ? projectRepository.findAll(pageable)
                : projectRepository.findAllByStatus(status, pageable);
    }

    @Transactional(readOnly = true)
    public long count() {
        TenantContext.requireTenantId();
        return projectRepository.count();
    }

    @Transactional(readOnly = true)
    public Project get(UUID id) {
        TenantContext.requireTenantId();
        return find(id);
    }

    @Transactional
    public Project create(AuthenticatedUser actor, ProjectDtos.ProjectRequest request) {
        TenantContext.requireTenantId();
        // trava o tenant: duas criações simultâneas não passam juntas pelo limite do plano
        planLimits.checkCanAddProject(currentTenant.requireForUpdate(), projectRepository.count());

        Project project = new Project();
        project.setName(request.name());
        project.setDescription(request.description());
        if (request.status() != null) {
            project.setStatus(request.status());
        }
        project.setCreatedBy(actor.userId());
        project = projectRepository.save(project);
        auditService.record(actor, AuditAction.CREATE, ENTITY, project.getId(), project.getName());
        return project;
    }

    @Transactional
    public Project update(AuthenticatedUser actor, UUID id, ProjectDtos.ProjectRequest request) {
        TenantContext.requireTenantId();
        Project project = find(id);
        if (request.version() == null) {
            throw ApiException.badRequest("Field 'version' is required to update");
        }
        if (request.version() != project.getVersion()) {
            throw ApiException.conflict("Resource was modified by someone else; reload and try again");
        }
        project.setName(request.name());
        project.setDescription(request.description());
        if (request.status() != null) {
            project.setStatus(request.status());
        }
        auditService.record(actor, AuditAction.UPDATE, ENTITY, project.getId(), project.getName());
        return project;
    }

    @Transactional
    public void delete(AuthenticatedUser actor, UUID id) {
        TenantContext.requireTenantId();
        Project project = find(id);
        projectRepository.delete(project);
        auditService.record(actor, AuditAction.DELETE, ENTITY, id, project.getName());
    }

    private Project find(UUID id) {
        return projectRepository.findById(id).orElseThrow(() -> ApiException.notFound("Project not found"));
    }
}
