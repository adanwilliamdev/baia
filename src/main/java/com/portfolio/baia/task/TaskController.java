package com.portfolio.baia.task;

import com.portfolio.baia.common.ApiException;
import com.portfolio.baia.common.PageResponse;
import com.portfolio.baia.common.Paging;
import com.portfolio.baia.security.AuthenticatedUser;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@RestController
@RequiredArgsConstructor
public class TaskController {

    private static final Sort NEWEST_FIRST = Sort.by(Sort.Direction.DESC, "createdAt");

    private static final Set<String> SORTABLE_FIELDS = new LinkedHashSet<>(List.of("createdAt", "updatedAt", "dueDate", "title"));

    private final TaskService taskService;

    /**
     * Filtros opcionais: status, priority, assigneeId, q (título/descrição), dueBefore (yyyy-MM-dd) e
     * overdue. Ordenação: sort (createdAt, updatedAt, dueDate, title) e dir (asc/desc).
     */
    @GetMapping("/api/projects/{projectId}/tasks")
    public PageResponse<TaskDtos.TaskResponse> listByProject(
            @PathVariable UUID projectId,
            @RequestParam(required = false) TaskStatus status,
            @RequestParam(required = false) TaskPriority priority,
            @RequestParam(required = false) UUID assigneeId,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dueBefore,
            @RequestParam(defaultValue = "false") boolean overdue,
            @RequestParam(required = false) String sort,
            @RequestParam(required = false) String dir,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        var filter = new TaskSpecs.Filter(projectId, assigneeId, status, priority, checkedQuery(q), dueBefore, overdue);
        var result = taskService.listByProject(filter, Paging.of(page, size, sortOf(sort, dir)));
        return PageResponse.from(result, TaskDtos.TaskResponse::from);
    }

    @PostMapping("/api/projects/{projectId}/tasks")
    @ResponseStatus(HttpStatus.CREATED)
    public TaskDtos.TaskResponse create(@AuthenticationPrincipal AuthenticatedUser actor,
                                        @PathVariable UUID projectId,
                                        @Valid @RequestBody TaskDtos.TaskRequest request) {
        return TaskDtos.TaskResponse.from(taskService.create(actor, projectId, request));
    }

    /** Tarefas atribuídas ao usuário autenticado, de todos os projetos do tenant. Aceita os mesmos filtros. */
    @GetMapping("/api/tasks/mine")
    public PageResponse<TaskDtos.TaskResponse> mine(
            @AuthenticationPrincipal AuthenticatedUser actor,
            @RequestParam(required = false) TaskStatus status,
            @RequestParam(required = false) TaskPriority priority,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dueBefore,
            @RequestParam(defaultValue = "false") boolean overdue,
            @RequestParam(required = false) String sort,
            @RequestParam(required = false) String dir,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        var filter = new TaskSpecs.Filter(null, actor.userId(), status, priority, checkedQuery(q), dueBefore, overdue);
        var result = taskService.listAssigned(filter, Paging.of(page, size, sortOf(sort, dir)));
        return PageResponse.from(result, TaskDtos.TaskResponse::from);
    }

    @GetMapping("/api/tasks/{id}")
    public TaskDtos.TaskResponse get(@PathVariable UUID id) {
        return TaskDtos.TaskResponse.from(taskService.get(id));
    }

    @PutMapping("/api/tasks/{id}")
    public TaskDtos.TaskResponse update(@AuthenticationPrincipal AuthenticatedUser actor,
                                        @PathVariable UUID id,
                                        @Valid @RequestBody TaskDtos.TaskRequest request) {
        return TaskDtos.TaskResponse.from(taskService.update(actor, id, request));
    }

    @PatchMapping("/api/tasks/{id}/status")
    public TaskDtos.TaskResponse updateStatus(@AuthenticationPrincipal AuthenticatedUser actor,
                                              @PathVariable UUID id,
                                              @Valid @RequestBody TaskDtos.UpdateTaskStatusRequest request) {
        return TaskDtos.TaskResponse.from(taskService.updateStatus(actor, id, request.status()));
    }

    @DeleteMapping("/api/tasks/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal AuthenticatedUser actor, @PathVariable UUID id) {
        taskService.delete(actor, id);
    }

    /** Só campos conhecidos podem ordenar a listagem (evita expor colunas internas e erros de SQL). */
    static Sort sortOf(String sort, String dir) {
        if (sort == null || sort.isBlank()) {
            return NEWEST_FIRST;
        }
        if (!SORTABLE_FIELDS.contains(sort)) {
            throw ApiException.badRequest("Unsupported sort field '" + sort + "' (allowed: "
                    + String.join(", ", SORTABLE_FIELDS) + ")");
        }
        Sort.Direction direction;
        if (dir == null || dir.isBlank() || dir.equalsIgnoreCase("asc")) {
            direction = Sort.Direction.ASC;
        } else if (dir.equalsIgnoreCase("desc")) {
            direction = Sort.Direction.DESC;
        } else {
            throw ApiException.badRequest("Unsupported sort direction '" + dir + "' (use asc or desc)");
        }
        Sort requested = Sort.by(direction, sort);
        // desempate estável: sem isso, páginas diferentes podem repetir ou pular itens com valores iguais
        return sort.equals("createdAt") ? requested : requested.and(NEWEST_FIRST);
    }

    private static String checkedQuery(String q) {
        if (q != null && q.length() > TaskSpecs.MAX_QUERY_LENGTH) {
            throw ApiException.badRequest("Query 'q' must have at most " + TaskSpecs.MAX_QUERY_LENGTH + " characters");
        }
        return q;
    }
}
