package com.portfolio.baia.task;

import com.portfolio.baia.common.ApiException;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Sort;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Testes unitários (sem Spring, sem Docker) da ordenação e do escape da busca de tarefas. */
class TaskQueryHelpersTest {

    @Test
    void defaultSortIsNewestFirst() {
        assertThat(TaskController.sortOf(null, null)).isEqualTo(Sort.by(Sort.Direction.DESC, "createdAt"));
        assertThat(TaskController.sortOf("  ", "desc")).isEqualTo(Sort.by(Sort.Direction.DESC, "createdAt"));
    }

    @Test
    void explicitSortAddsAStableTieBreaker() {
        Sort sort = TaskController.sortOf("dueDate", "asc");
        assertThat(sort).isEqualTo(Sort.by(Sort.Direction.ASC, "dueDate").and(Sort.by(Sort.Direction.DESC, "createdAt")));
    }

    @Test
    void sortingByCreatedAtDoesNotDuplicateTheProperty() {
        Sort sort = TaskController.sortOf("createdAt", "asc");
        assertThat(sort).isEqualTo(Sort.by(Sort.Direction.ASC, "createdAt"));
    }

    @Test
    void unknownSortFieldOrDirectionIsRejected() {
        assertThatThrownBy(() -> TaskController.sortOf("createdBy", "asc")).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> TaskController.sortOf("title; drop table tasks", null)).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> TaskController.sortOf("title", "sideways")).isInstanceOf(ApiException.class);
    }

    @Test
    void likeWildcardsInTheSearchTermAreEscaped() {
        assertThat(TaskSpecs.escapeLike("100%_done")).isEqualTo("100\\%\\_done");
        assertThat(TaskSpecs.escapeLike("a\\b")).isEqualTo("a\\\\b");
    }
}
