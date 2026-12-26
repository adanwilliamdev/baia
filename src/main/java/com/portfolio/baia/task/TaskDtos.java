package com.portfolio.baia.task;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public final class TaskDtos {

    private TaskDtos() {
    }

    /**
     * Criação e atualização (PUT). status/priority nulos mantêm o valor atual (ou o padrão na criação);
     * assigneeId/dueDate nulos limpam o campo.
     */
    public record TaskRequest(
            @NotBlank @Size(max = 255) String title,
            @Size(max = 5000) String description,
            TaskStatus status,
            TaskPriority priority,
            UUID assigneeId,
            LocalDate dueDate,
            /** Obrigatória no PUT (ignorada no POST): versão lida pelo cliente; se estiver desatualizada, 409. */
            Long version) {
    }

    public record UpdateTaskStatusRequest(@NotNull TaskStatus status) {
    }

    public record TaskResponse(UUID id, UUID projectId, String title, String description, TaskStatus status,
                               TaskPriority priority, UUID assigneeId, LocalDate dueDate, UUID createdBy,
                               Instant createdAt, Instant updatedAt, long version) {
        public static TaskResponse from(Task t) {
            return new TaskResponse(t.getId(), t.getProjectId(), t.getTitle(), t.getDescription(), t.getStatus(),
                    t.getPriority(), t.getAssigneeId(), t.getDueDate(), t.getCreatedBy(), t.getCreatedAt(),
                    t.getUpdatedAt(), t.getVersion());
        }
    }
}
