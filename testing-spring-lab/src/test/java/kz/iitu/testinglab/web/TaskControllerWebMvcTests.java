package kz.iitu.testinglab.web;

import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.hasSize;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDateTime;
import java.util.List;
import kz.iitu.testinglab.task.InvalidPageRequestException;
import kz.iitu.testinglab.task.Task;
import kz.iitu.testinglab.task.TaskNotFoundException;
import kz.iitu.testinglab.task.TaskService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Web slice: only MVC infrastructure, TaskController and the @RestControllerAdvice are loaded.
 * No HTTP server, no database; TaskService is replaced by a Mockito bean.
 */
@Tag("slice")
@WebMvcTest(TaskController.class)
@DisplayName("TaskController web slice (@WebMvcTest + MockMvc)")
class TaskControllerWebMvcTests {

    private static final LocalDateTime CREATED = LocalDateTime.of(2026, 11, 24, 10, 15, 30);

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private TaskService service;

    private static Task task(long id, String title, boolean completed) {
        return new Task(id, title, completed, CREATED);
    }

    @Test
    @DisplayName("GET /api/tasks returns the first page as JSON")
    void listTasks() throws Exception {
        when(service.list(0, 20, "id", "asc", null)).thenReturn(new PageImpl<>(
                List.of(task(1, "Write unit tests", false), task(2, "Review coverage", true)),
                PageRequest.of(0, 20), 2));

        mvc.perform(get("/api/tasks"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.content", hasSize(2)))
                .andExpect(jsonPath("$.content[0].id").value(1))
                .andExpect(jsonPath("$.content[0].title").value("Write unit tests"))
                .andExpect(jsonPath("$.content[1].completed").value(true))
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.first").value(true))
                .andExpect(jsonPath("$.last").value(true));
    }

    @Test
    @DisplayName("GET /api/tasks passes page, size, sort, direction and filter to the service")
    void listTasksWithPagingAndSorting() throws Exception {
        when(service.list(1, 2, "title", "desc", true)).thenReturn(new PageImpl<>(
                List.of(task(3, "C task", true)), PageRequest.of(1, 2), 3));

        mvc.perform(get("/api/tasks")
                        .param("page", "1").param("size", "2")
                        .param("sort", "title").param("direction", "desc")
                        .param("completed", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.size").value(2))
                .andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.last").value(true));

        verify(service).list(1, 2, "title", "desc", true);
    }

    @Test
    @DisplayName("GET /api/tasks returns an empty page when nothing matches")
    void emptyPage() throws Exception {
        when(service.list(5, 20, "id", "asc", null)).thenReturn(new PageImpl<>(List.of(), PageRequest.of(5, 20), 0));

        mvc.perform(get("/api/tasks").param("page", "5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(0)))
                .andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    @DisplayName("service exception for an invalid page is mapped to 400 Problem Detail")
    void invalidPageFromService() throws Exception {
        when(service.list(-1, 20, "id", "asc", null))
                .thenThrow(new InvalidPageRequestException("page must be 0 or greater"));

        mvc.perform(get("/api/tasks").param("page", "-1"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.title").value("Invalid request"))
                .andExpect(jsonPath("$.detail").value("page must be 0 or greater"));
    }

    @Test
    @DisplayName("non-numeric page parameter is rejected with 400 before the service is called")
    void nonNumericPage() throws Exception {
        mvc.perform(get("/api/tasks").param("page", "abc"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(service);
    }

    @Test
    @DisplayName("GET /api/tasks/{id} returns the task fields")
    void getTask() throws Exception {
        when(service.findById(1L)).thenReturn(task(1, "Write unit tests", false));

        mvc.perform(get("/api/tasks/{id}", 1))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.title").value("Write unit tests"))
                .andExpect(jsonPath("$.completed").value(false))
                .andExpect(jsonPath("$.createdAt").value("2026-11-24T10:15:30"));
    }

    @Test
    @DisplayName("GET /api/tasks/{id} for a task that does not exist returns 404")
    void taskDoesNotExist() throws Exception {
        when(service.findById(99L)).thenThrow(new TaskNotFoundException(99L));

        mvc.perform(get("/api/tasks/{id}", 99))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.title").value("Task not found"))
                .andExpect(jsonPath("$.detail").value("Task 99 was not found"));
    }

    @Test
    @DisplayName("POST /api/tasks creates a task: 201, Location header and JSON body")
    void createTask() throws Exception {
        when(service.create("Prepare report")).thenReturn(task(3, "Prepare report", false));

        mvc.perform(post("/api/tasks")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Prepare report\"}"))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", endsWith("/api/tasks/3")))
                .andExpect(jsonPath("$.id").value(3))
                .andExpect(jsonPath("$.title").value("Prepare report"))
                .andExpect(jsonPath("$.completed").value(false));
    }

    @Test
    @DisplayName("POST /api/tasks with a blank title is invalid: 400, service not called")
    void createBlankTitle() throws Exception {
        mvc.perform(post("/api/tasks")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"   \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));

        verifyNoInteractions(service);
    }

    @Test
    @DisplayName("POST /api/tasks with a 101-character title is invalid")
    void createTooLongTitle() throws Exception {
        mvc.perform(post("/api/tasks")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"" + "a".repeat(101) + "\"}"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(service);
    }

    @Test
    @DisplayName("POST /api/tasks with malformed JSON returns 400")
    void createMalformedJson() throws Exception {
        mvc.perform(post("/api/tasks")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(service);
    }

    @Test
    @DisplayName("PATCH /api/tasks/{id} updates the completion status")
    void updateStatus() throws Exception {
        when(service.updateCompleted(1L, true)).thenReturn(task(1, "Write unit tests", true));

        mvc.perform(patch("/api/tasks/{id}", 1)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"completed\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.completed").value(true));
    }

    @Test
    @DisplayName("PATCH /api/tasks/{id} without the completed field returns 400")
    void updateStatusMissingField() throws Exception {
        mvc.perform(patch("/api/tasks/{id}", 1)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(service);
    }

    @Test
    @Tag("coverage-gap") // added after the first JaCoCo report: delete endpoint was never executed
    @DisplayName("DELETE /api/tasks/{id} returns 204")
    void deleteTask() throws Exception {
        mvc.perform(delete("/api/tasks/{id}", 1))
                .andExpect(status().isNoContent());

        verify(service).delete(1L);
    }

    @Test
    @Tag("coverage-gap")
    @DisplayName("DELETE /api/tasks/{id} for a missing task returns 404")
    void deleteMissingTask() throws Exception {
        doThrow(new TaskNotFoundException(7L)).when(service).delete(anyLong());

        mvc.perform(delete("/api/tasks/{id}", 7))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Task 7 was not found"));
    }

    @Test
    @Tag("coverage-gap") // added after the first JaCoCo report: search endpoint was never executed
    @DisplayName("GET /api/tasks/search returns the matching tasks")
    void searchTasks() throws Exception {
        when(service.search("cover")).thenReturn(List.of(task(2, "Review coverage", true)));

        mvc.perform(get("/api/tasks/search").param("q", "cover"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].title").value("Review coverage"));
    }

    @Test
    @Tag("coverage-gap")
    @DisplayName("GET /api/tasks/search without q returns 400")
    void searchWithoutQuery() throws Exception {
        mvc.perform(get("/api/tasks/search"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(service);
    }
}
