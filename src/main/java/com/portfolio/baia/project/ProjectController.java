package com.portfolio.baia.project;

import org.springframework.security.access.prepost.PreAuthorize;
import com.portfolio.baia.common.PageResponse;
import com.portfolio.baia.common.Paging;
import com.portfolio.baia.security.AuthenticatedUser;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/projects")
@RequiredArgsConstructor
public class ProjectController {

    private final ProjectService projectService;

    @GetMapping
    public PageResponse<ProjectDtos.ProjectResponse> list(@RequestParam(required = false) ProjectStatus status,
                                                          @RequestParam(defaultValue = "0") int page,
                                                          @RequestParam(defaultValue = "20") int size) {
        var pageable = Paging.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));
        return PageResponse.from(projectService.list(status, pageable), ProjectDtos.ProjectResponse::from);
    }

    @GetMapping("/{id}")
    public ProjectDtos.ProjectResponse get(@PathVariable UUID id) {
        return ProjectDtos.ProjectResponse.from(projectService.get(id));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ProjectDtos.ProjectResponse create(@AuthenticationPrincipal AuthenticatedUser actor,
                                              @Valid @RequestBody ProjectDtos.ProjectRequest request) {
        return ProjectDtos.ProjectResponse.from(projectService.create(actor, request));
    }

    @PutMapping("/{id}")
    public ProjectDtos.ProjectResponse update(@AuthenticationPrincipal AuthenticatedUser actor,
                                              @PathVariable UUID id,
                                              @Valid @RequestBody ProjectDtos.ProjectRequest request) {
        return ProjectDtos.ProjectResponse.from(projectService.update(actor, id, request));
    }

    /** Apaga também as tarefas (cascade), por isso só administradores. */
    @PreAuthorize("hasAnyRole('TENANT_ADMIN', 'PLATFORM_ADMIN')")
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal AuthenticatedUser actor, @PathVariable UUID id) {
        projectService.delete(actor, id);
    }
}
