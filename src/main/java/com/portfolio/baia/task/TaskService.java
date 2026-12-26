package com.portfolio.baia.task;

import java.util.Objects;
import com.portfolio.baia.audit.AuditAction;
import com.portfolio.baia.audit.AuditService;
import com.portfolio.baia.common.ApiException;
import com.portfolio.baia.multitenancy.TenantContext;
import com.portfolio.baia.project.ProjectRepository;
import com.portfolio.baia.security.AuthenticatedUser;
import com.portfolio.baia.tenant.CurrentTenant;
import com.portfolio.baia.user.Role;
import com.portfolio.baia.user.User;
import com.portfolio.baia.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class TaskService {

    private static final String ENTITY = "TASK";

    private final TaskRepository taskRepository;
    private final ProjectRepository projectRepository;
    private final UserRepository userRepository;
    private final CurrentTenant currentTenant;
    private final AuditService auditService;

    @Transactional(readOnly = true)
    public Page<Task> listByProject(TaskSpecs.Filter filter, Pageable pageable) {
        TenantContext.requireTenantId();
        requireProject(filter.projectId());
        return taskRepository.findAll(TaskSpecs.of(filter, LocalDate.now()), pageable);
    }

    /** Tarefas atribuídas a um usuário, de todos os projetos do tenant (o filtro já traz o assignee). */
    @Transactional(readOnly = true)
    public Page<Task> listAssigned(TaskSpecs.Filter filter, Pageable pageable) {
        TenantContext.requireTenantId();
        return taskRepository.findAll(TaskSpecs.of(filter, LocalDate.now()), pageable);
    }

    @Transactional(readOnly = true)
    public Task get(UUID id) {
        TenantContext.requireTenantId();
        return find(id);
    }

    @Transactional
    public Task create(AuthenticatedUser actor, UUID projectId, TaskDtos.TaskRequest request) {
        TenantContext.requireTenantId();
        requireProject(projectId);
        validateAssignee(request.assigneeId());

        Task task = new Task();
        task.setProjectId(projectId);
        apply(task, request);
        task.setCreatedBy(actor.userId());
        task = taskRepository.save(task);
        auditService.record(actor, AuditAction.CREATE, ENTITY, task.getId(), task.getTitle());
        return task;
    }

    @Transactional
    public Task update(AuthenticatedUser actor, UUID id, TaskDtos.TaskRequest request) {
        TenantContext.requireTenantId();
        Task task = find(id);
        checkVersion(request.version(), task.getVersion());
        // só valida quando muda: um responsável desativado não pode travar a edição da tarefa
        if (!Objects.equals(request.assigneeId(), task.getAssigneeId())) {
            validateAssignee(request.assigneeId());
        }
        apply(task, request);
        auditService.record(actor, AuditAction.UPDATE, ENTITY, task.getId(), task.getTitle());
        return task;
    }

    @Transactional
    public Task updateStatus(AuthenticatedUser actor, UUID id, TaskStatus status) {
        TenantContext.requireTenantId();
        Task task = find(id);
        TaskStatus previous = task.getStatus();
        task.setStatus(status);
        auditService.record(actor, AuditAction.UPDATE, ENTITY, task.getId(), "status " + previous + " -> " + status);
        return task;
    }

    @Transactional
    public void delete(AuthenticatedUser actor, UUID id) {
        TenantContext.requireTenantId();
        Task task = find(id);
        if (actor.role() == Role.MEMBER && !actor.userId().equals(task.getCreatedBy())) {
            throw ApiException.forbidden("Only the creator or an administrator can delete a task");
        }
        taskRepository.delete(task);
        auditService.record(actor, AuditAction.DELETE, ENTITY, id, task.getTitle());
    }

    private static void checkVersion(Long expected, long current) {
        if (expected == null) {
            throw ApiException.badRequest("Field 'version' is required to update");
        }
        if (expected != current) {
            throw ApiException.conflict("Resource was modified by someone else; reload and try again");
        }
    }

    private static void apply(Task task, TaskDtos.TaskRequest request) {
        task.setTitle(request.title());
        task.setDescription(request.description());
        if (request.status() != null) {
            task.setStatus(request.status());
        }
        if (request.priority() != null) {
            task.setPriority(request.priority());
        }
        task.setAssigneeId(request.assigneeId());
        task.setDueDate(request.dueDate());
    }

    /** users mora em public (sem FK a partir do schema do tenant), então a regra fica aqui. */
    private void validateAssignee(UUID assigneeId) {
        if (assigneeId == null) {
            return;
        }
        UUID tenantId = currentTenant.require().getId();
        userRepository.findByIdAndTenantId(assigneeId, tenantId)
                .filter(User::isEnabled)
                .orElseThrow(() -> ApiException.badRequest("Assignee must be an active user of this tenant"));
    }

    private void requireProject(UUID projectId) {
        if (!projectRepository.existsById(projectId)) {
            throw ApiException.notFound("Project not found");
        }
    }

    private Task find(UUID id) {
        return taskRepository.findById(id).orElseThrow(() -> ApiException.notFound("Task not found"));
    }
}
