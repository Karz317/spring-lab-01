package kz.iitu.testinglab.task;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

/**
 * Unit tests (base of the pyramid): no Spring context, no database.
 * TaskRepository is a Mockito mock; the clock is fixed, so dates are deterministic.
 */
@Tag("unit")
@ExtendWith(MockitoExtension.class)
@DisplayName("TaskService unit tests (JUnit 5 + Mockito)")
class TaskServiceTests {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 11, 24, 10, 15, 30);

    @Mock
    private TaskRepository repository;

    private TaskService service;
    private Task openTask;

    @BeforeEach
    void setUp() {
        Clock fixedClock = Clock.fixed(NOW.toInstant(ZoneOffset.UTC), ZoneOffset.UTC);
        service = new TaskService(repository, fixedClock);
        openTask = new Task(1L, "Write unit tests", false, NOW);
    }

    @AfterEach
    void tearDown() {
        openTask = null;
    }

    @Nested
    @DisplayName("create")
    class Create {

        @Test
        @DisplayName("saves a new open task with a trimmed title and the current date")
        void createsTask() {
            when(repository.save(any(Task.class))).thenAnswer(call -> call.getArgument(0));

            Task created = service.create("  Prepare lab 12 report  ");

            assertNotNull(created);
            assertAll(
                    () -> assertEquals("Prepare lab 12 report", created.getTitle()),
                    () -> assertFalse(created.isCompleted()),
                    () -> assertEquals(NOW, created.getCreatedAt()));

            ArgumentCaptor<Task> saved = ArgumentCaptor.forClass(Task.class);
            verify(repository).save(saved.capture()); // save(...) is called exactly once
            assertEquals("Prepare lab 12 report", saved.getValue().getTitle());
        }

        @ParameterizedTest(name = "title [{0}] is rejected")
        @NullAndEmptySource
        @ValueSource(strings = {"   ", "\t"})
        @DisplayName("rejects a blank title without touching the repository")
        void rejectsBlankTitle(String title) {
            IllegalArgumentException ex = assertThrows(IllegalArgumentException.class, () -> service.create(title));

            assertEquals("Task title must not be blank", ex.getMessage());
            verify(repository, never()).save(any());
        }
    }

    @Nested
    @DisplayName("findById")
    class FindById {

        @Test
        @DisplayName("returns an existing task")
        void returnsExistingTask() {
            when(repository.findById(1L)).thenReturn(Optional.of(openTask));

            Task found = service.findById(1L);

            assertSame(openTask, found);
            assertEquals("Write unit tests", found.getTitle());
            verify(repository).findById(1L); // findById(...) is called on retrieval
        }

        @Test
        @DisplayName("throws a clear not-found result when the repository returns Optional.empty()")
        void missingTask() {
            when(repository.findById(99L)).thenReturn(Optional.empty());

            TaskNotFoundException ex = assertThrows(TaskNotFoundException.class, () -> service.findById(99L));

            assertAll(
                    () -> assertEquals(99L, ex.getTaskId()),
                    () -> assertEquals("Task 99 was not found", ex.getMessage()));
            verify(repository).findById(99L);
            verifyNoMoreInteractions(repository);
        }
    }

    @Nested
    @DisplayName("updateCompleted")
    class UpdateCompleted {

        @Test
        @DisplayName("marks an open task as completed and saves it")
        void completesTask() {
            when(repository.findById(1L)).thenReturn(Optional.of(openTask));
            when(repository.save(openTask)).thenReturn(openTask);

            Task updated = service.updateCompleted(1L, true);

            assertTrue(updated.isCompleted());
            verify(repository).save(openTask);
        }

        @Test
        @DisplayName("reopens a completed task")
        void reopensTask() {
            Task done = new Task(2L, "Done already", true, NOW);
            when(repository.findById(2L)).thenReturn(Optional.of(done));
            when(repository.save(done)).thenReturn(done);

            assertFalse(service.updateCompleted(2L, false).isCompleted());
        }

        @Test
        @Tag("coverage-gap") // added after the first JaCoCo report: branch "status unchanged"
        @DisplayName("does not save when the task already has the requested status")
        void unchangedStatusIsNotSaved() {
            Task done = new Task(2L, "Done already", true, NOW);
            when(repository.findById(2L)).thenReturn(Optional.of(done));

            Task result = service.updateCompleted(2L, true);

            assertTrue(result.isCompleted());
            verify(repository, never()).save(any());
        }

        @Test
        @DisplayName("throws not-found for a missing task")
        void missingTask() {
            when(repository.findById(42L)).thenReturn(Optional.empty());

            assertThrows(TaskNotFoundException.class, () -> service.updateCompleted(42L, true));
            verify(repository, never()).save(any());
        }
    }

    @Nested
    @DisplayName("delete")
    class Delete {

        @Test
        @DisplayName("deletes an existing task")
        void deletesTask() {
            when(repository.existsById(5L)).thenReturn(true);

            service.delete(5L);

            verify(repository).deleteById(5L);
        }

        @Test
        @Tag("coverage-gap") // added after the first JaCoCo report: branch "task does not exist"
        @DisplayName("throws not-found and deletes nothing for a missing task")
        void missingTask() {
            when(repository.existsById(5L)).thenReturn(false);

            assertThrows(TaskNotFoundException.class, () -> service.delete(5L));
            verify(repository, never()).deleteById(anyLong());
        }
    }

    @Nested
    @DisplayName("list (pagination and sorting)")
    class ListTasks {

        @Test
        @DisplayName("builds the page request with sort direction and a stable id tie-breaker")
        void buildsPageRequest() {
            when(repository.findAll(any(Pageable.class))).thenReturn(new PageImpl<>(List.of(openTask)));

            Page<Task> page = service.list(1, 5, "title", "DESC", null);

            assertEquals(1, page.getContent().size());
            ArgumentCaptor<Pageable> request = ArgumentCaptor.forClass(Pageable.class);
            verify(repository).findAll(request.capture());
            Pageable pageable = request.getValue();
            assertAll(
                    () -> assertEquals(1, pageable.getPageNumber()),
                    () -> assertEquals(5, pageable.getPageSize()),
                    () -> assertEquals(Sort.Direction.DESC, pageable.getSort().getOrderFor("title").getDirection()),
                    () -> assertEquals(Sort.Direction.ASC, pageable.getSort().getOrderFor("id").getDirection()));
        }

        @Test
        @DisplayName("sorting by id does not add a second id order")
        void sortById() {
            when(repository.findAll(any(Pageable.class))).thenReturn(Page.empty());

            service.list(0, 20, "id", "asc", null);

            ArgumentCaptor<Pageable> request = ArgumentCaptor.forClass(Pageable.class);
            verify(repository).findAll(request.capture());
            assertEquals(1, request.getValue().getSort().stream().count());
        }

        @Test
        @Tag("coverage-gap") // added after the first JaCoCo report: branch "completed filter given"
        @DisplayName("uses the derived query when a completion filter is given")
        void filterByStatus() {
            when(repository.findByCompleted(eq(true), any(Pageable.class))).thenReturn(Page.empty());

            Page<Task> page = service.list(0, 10, "createdAt", "asc", true);

            assertTrue(page.isEmpty());
            verify(repository).findByCompleted(eq(true), any(Pageable.class));
            verify(repository, never()).findAll(any(Pageable.class));
        }

        @ParameterizedTest(name = "page={0}, size={1}, sort={2}, direction={3} -> {4}")
        @CsvSource({
                "-1, 10,  id,    asc,  page must be 0 or greater",
                "0,  0,   id,    asc,  size must be between 1 and 100",
                "0,  101, id,    asc,  size must be between 1 and 100",
                "0,  10,  owner, asc,  'sort must be one of id, title, completed, createdAt'",
                "0,  10,  id,    up,   direction must be asc or desc"
        })
        @DisplayName("rejects invalid page parameters before calling the repository")
        void rejectsInvalidParameters(int page, int size, String sort, String direction, String message) {
            InvalidPageRequestException ex = assertThrows(InvalidPageRequestException.class,
                    () -> service.list(page, size, sort, direction, null));

            assertEquals(message, ex.getMessage());
            verifyNoInteractions(repository);
        }
    }

    @Nested
    @DisplayName("search")
    class Search {

        @Test
        @DisplayName("passes the trimmed text to the custom query")
        void searches() {
            when(repository.searchByTitle("unit")).thenReturn(List.of(openTask));

            assertEquals(List.of(openTask), service.search("  unit "));
        }

        @Test
        @DisplayName("rejects blank search text")
        void rejectsBlank() {
            assertThrows(IllegalArgumentException.class, () -> service.search(" "));
            verifyNoInteractions(repository);
        }
    }
}
