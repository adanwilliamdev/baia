package com.portfolio.baia.task;

import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.time.Instant;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.UUID;

public interface TaskRepository extends JpaRepository<Task, UUID>, JpaSpecificationExecutor<Task> {

    /** Tira o responsável das tarefas de um usuário removido (users fica em outro schema, sem FK). */
    @Modifying
    @Query("""
            update Task t set t.assigneeId = null, t.updatedAt = :now, t.version = t.version + 1
            where t.assigneeId = :userId
            """)
    int unassign(@Param("userId") UUID userId, @Param("now") Instant now);
}
