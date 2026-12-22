package com.portfolio.baia.task;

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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequiredArgsConstructor
public class TaskCommentController {

    /** Conversa em ordem cronológica: o mais antigo primeiro. */
    private static final Sort OLDEST_FIRST = Sort.by(Sort.Direction.ASC, "createdAt");

    private final TaskCommentService commentService;

    @GetMapping("/api/tasks/{taskId}/comments")
    public PageResponse<TaskCommentDtos.CommentResponse> list(@PathVariable UUID taskId,
                                                              @RequestParam(defaultValue = "0") int page,
                                                              @RequestParam(defaultValue = "20") int size) {
        var result = commentService.list(taskId, Paging.of(page, size, OLDEST_FIRST));
        return PageResponse.from(result, TaskCommentDtos.CommentResponse::from);
    }

    @PostMapping("/api/tasks/{taskId}/comments")
    @ResponseStatus(HttpStatus.CREATED)
    public TaskCommentDtos.CommentResponse add(@AuthenticationPrincipal AuthenticatedUser actor,
                                               @PathVariable UUID taskId,
                                               @Valid @RequestBody TaskCommentDtos.CommentRequest request) {
        return TaskCommentDtos.CommentResponse.from(commentService.add(actor, taskId, request.body()));
    }

    @PutMapping("/api/comments/{id}")
    public TaskCommentDtos.CommentResponse update(@AuthenticationPrincipal AuthenticatedUser actor,
                                                  @PathVariable UUID id,
                                                  @Valid @RequestBody TaskCommentDtos.CommentRequest request) {
        return TaskCommentDtos.CommentResponse.from(commentService.update(actor, id, request.body()));
    }

    @DeleteMapping("/api/comments/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal AuthenticatedUser actor, @PathVariable UUID id) {
        commentService.delete(actor, id);
    }
}
