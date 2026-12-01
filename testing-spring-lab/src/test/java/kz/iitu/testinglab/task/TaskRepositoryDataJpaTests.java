package kz.iitu.testinglab.task;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

/**
 * Persistence slice: only JPA, Hibernate, the repository and an embedded H2 database are started.
 * Controllers, services and the web server are not part of this context.
 * Every test runs in a transaction that is rolled back afterwards.
 */
@Tag("slice")
@DataJpaTest
@DisplayName("TaskRepository persistence slice (@DataJpaTest)")
class TaskRepositoryDataJpaTests {

    private static final LocalDateTime T1 = LocalDateTime.of(2026, 11, 24, 9, 0, 0);
    private static final LocalDateTime T2 = LocalDateTime.of(2026, 11, 24, 9, 30, 0);
    private static final LocalDateTime T3 = LocalDateTime.of(2026, 11, 24, 10, 0, 0);

    @Autowired
    private TaskRepository repository;

    @PersistenceContext
    private EntityManager entityManager;

    private Long openId;
    private Long doneId;

    @BeforeEach
    void saveTwoTasks() {
        openId = repository.save(new Task("Write slice tests", T1)).getId();
        Task done = new Task("Review coverage", T2);
        done.setCompleted(true);
        doneId = repository.save(done).getId();

        // Write to the database and forget the cached entities,
        // so the reads below really come from SQL.
        entityManager.flush();
        entityManager.clear();
    }

    @Test
    @DisplayName("saved tasks are read back with title, completion status and creation date")
    void savesAndReadsBack() {
        Task open = repository.findById(openId).orElseThrow();
        Task done = repository.findById(doneId).orElseThrow();

        assertThat(open.getTitle()).isEqualTo("Write slice tests");
        assertThat(open.isCompleted()).isFalse();
        assertThat(open.getCreatedAt()).isEqualTo(T1);
        assertThat(done.getTitle()).isEqualTo("Review coverage");
        assertThat(done.isCompleted()).isTrue();
        assertThat(repository.findAll()).hasSize(2);
    }

    @Test
    @DisplayName("a completion-status change is persisted")
    void updatesStatus() {
        Task open = repository.findById(openId).orElseThrow();
        open.setCompleted(true);
        repository.saveAndFlush(open);
        entityManager.clear();

        assertThat(repository.findById(openId)).get().extracting(Task::isCompleted).isEqualTo(true);
    }

    @Test
    @DisplayName("derived query findByCompleted returns only tasks with that status")
    void findByCompleted() {
        Page<Task> done = repository.findByCompleted(true, PageRequest.of(0, 10));
        Page<Task> open = repository.findByCompleted(false, PageRequest.of(0, 10));

        assertThat(done.getContent()).extracting(Task::getTitle).containsExactly("Review coverage");
        assertThat(open.getContent()).extracting(Task::getTitle).containsExactly("Write slice tests");
    }

    @Test
    @DisplayName("custom JPQL search is case-insensitive and ordered by creation date")
    void searchByTitle() {
        repository.save(new Task("Cover the delete endpoint", T3));

        List<Task> found = repository.searchByTitle("COVER");

        assertThat(found).extracting(Task::getTitle)
                .containsExactly("Review coverage", "Cover the delete endpoint");
        assertThat(repository.searchByTitle("nothing like this")).isEmpty();
    }

    @Test
    @DisplayName("paging and sorting: page boundaries and order by title")
    void pagingAndSorting() {
        repository.save(new Task("Add pagination", T3));

        Page<Task> first = repository.findAll(PageRequest.of(0, 2, Sort.by("title")));
        Page<Task> second = repository.findAll(PageRequest.of(1, 2, Sort.by("title")));
        Page<Task> beyond = repository.findAll(PageRequest.of(5, 2, Sort.by("title")));

        assertThat(first.getContent()).extracting(Task::getTitle)
                .containsExactly("Add pagination", "Review coverage");
        assertThat(second.getContent()).extracting(Task::getTitle).containsExactly("Write slice tests");
        assertThat(first.getTotalElements()).isEqualTo(3);
        assertThat(first.getTotalPages()).isEqualTo(2);
        assertThat(second.isLast()).isTrue();
        assertThat(beyond.getContent()).isEmpty();
    }
}
