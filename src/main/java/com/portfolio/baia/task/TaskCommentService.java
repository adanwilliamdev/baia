package com.portfolio.baia.task;

import com.portfolio.baia.audit.AuditAction;
import com.portfolio.baia.audit.AuditService;
import com.portfolio.baia.common.ApiException;
import com.portfolio.baia.multitenancy.TenantContext;
import com.portfolio.baia.security.AuthenticatedUser;
import com.portfolio.baia.user.Role;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Objects;
import java.util.UUID;

/**
 * Comentários de tarefas. Qualquer usuário do tenant comenta e lê; só o AUTOR edita; o autor ou um
 * administrador (do tenant ou da plataforma) remove, para permitir moderação.
 * O texto do comentário não vai para a auditoria (só o vínculo com a tarefa), para não duplicar conteúdo.
 */
@Service
@RequiredArgsConstructor
public class TaskCommentService {

    private static final String ENTITY = "COMMENT";

    private final TaskCommentRepository commentRepository;
    private final TaskRepository taskRepository;
    private final AuditService auditService;

    @Transactional(readOnly = true)
    public Page<TaskComment> list(UUID taskId, Pageable pageable) {
        TenantContext.requireTenantId();
        requireTask(taskId);
        return commentRepository.findAllByTaskId(taskId, pageable);
    }

    @Transactional
    public TaskComment add(AuthenticatedUser actor, UUID taskId, String body) {
        TenantContext.requireTenantId();
        requireTask(taskId);

        TaskComment comment = new TaskComment();
        comment.setTaskId(taskId);
        comment.setAuthorId(actor.userId());
        comment.setAuthorUsername(actor.username());
        comment.setBody(body.trim());
        comment = commentRepository.save(comment);
        auditService.record(actor, AuditAction.CREATE, ENTITY, comment.getId(), "task " + taskId);
        return comment;
    }

    @Transactional
    public TaskComment update(AuthenticatedUser actor, UUID id, String body) {
        TenantContext.requireTenantId();
        TaskComment comment = find(id);
        if (!isAuthor(actor, comment)) {
            throw ApiException.forbidden("Only the author can edit a comment");
        }
        comment.setBody(body.trim());
        auditService.record(actor, AuditAction.UPDATE, ENTITY, comment.getId(), "task " + comment.getTaskId());
        return comment;
    }

    @Transactional
    public void delete(AuthenticatedUser actor, UUID id) {
        TenantContext.requireTenantId();
        TaskComment comment = find(id);
        if (!isAuthor(actor, comment) && !isAdmin(actor)) {
            throw ApiException.forbidden("Only the author or an administrator can delete a comment");
        }
        commentRepository.delete(comment);
        auditService.record(actor, AuditAction.DELETE, ENTITY, id, "task " + comment.getTaskId());
    }

    private static boolean isAuthor(AuthenticatedUser actor, TaskComment comment) {
        return Objects.equals(actor.userId(), comment.getAuthorId());
    }

    private static boolean isAdmin(AuthenticatedUser actor) {
        return actor.role() == Role.TENANT_ADMIN || actor.role() == Role.PLATFORM_ADMIN;
    }

    private void requireTask(UUID taskId) {
        if (!taskRepository.existsById(taskId)) {
            throw ApiException.notFound("Task not found");
        }
    }

    private TaskComment find(UUID id) {
        return commentRepository.findById(id).orElseThrow(() -> ApiException.notFound("Comment not found"));
    }
}
