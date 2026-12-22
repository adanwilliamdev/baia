package com.portfolio.baia.task;

import org.springframework.data.jpa.domain.Specification;

import java.time.LocalDate;
import java.util.Locale;
import java.util.UUID;

/** Monta os filtros dinâmicos da listagem de tarefas. Todos os campos do filtro são opcionais. */
public final class TaskSpecs {

    public static final int MAX_QUERY_LENGTH = 100;

    private TaskSpecs() {
    }

    /**
     * @param q       busca (sem diferenciar maiúsculas) no título e na descrição
     * @param dueBefore só tarefas com prazo ANTERIOR a esta data (tarefas sem prazo ficam de fora)
     * @param overdue true = só tarefas com prazo vencido que ainda não estão DONE
     */
    public record Filter(UUID projectId, UUID assigneeId, TaskStatus status, TaskPriority priority,
                         String q, LocalDate dueBefore, boolean overdue) {
    }

    public static Specification<Task> of(Filter filter, LocalDate today) {
        Specification<Task> spec = (root, query, cb) -> cb.conjunction();
        if (filter.projectId() != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("projectId"), filter.projectId()));
        }
        if (filter.assigneeId() != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("assigneeId"), filter.assigneeId()));
        }
        if (filter.status() != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("status"), filter.status()));
        }
        if (filter.priority() != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("priority"), filter.priority()));
        }
        if (filter.q() != null && !filter.q().isBlank()) {
            String pattern = "%" + escapeLike(filter.q().trim().toLowerCase(Locale.ROOT)) + "%";
            spec = spec.and((root, query, cb) -> cb.or(
                    cb.like(cb.lower(root.<String>get("title")), pattern, '\\'),
                    cb.like(cb.lower(root.<String>get("description")), pattern, '\\')));
        }
        if (filter.dueBefore() != null) {
            spec = spec.and((root, query, cb) -> cb.lessThan(root.<LocalDate>get("dueDate"), filter.dueBefore()));
        }
        if (filter.overdue()) {
            spec = spec.and((root, query, cb) -> cb.and(
                    cb.lessThan(root.<LocalDate>get("dueDate"), today),
                    cb.notEqual(root.get("status"), TaskStatus.DONE)));
        }
        return spec;
    }

    /** O termo digitado é literal: % e _ não podem virar curingas do LIKE. */
    static String escapeLike(String term) {
        return term.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
