package com.portfolio.baia.task;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.UUID;

public final class TaskCommentDtos {

    private TaskCommentDtos() {
    }

    public record CommentRequest(@NotBlank @Size(max = 5000) String body) {
    }

    public record CommentResponse(UUID id, UUID taskId, UUID authorId, String authorUsername, String body,
                                  Instant createdAt, Instant updatedAt) {
        public static CommentResponse from(TaskComment c) {
            return new CommentResponse(c.getId(), c.getTaskId(), c.getAuthorId(), c.getAuthorUsername(),
                    c.getBody(), c.getCreatedAt(), c.getUpdatedAt());
        }
    }
}
