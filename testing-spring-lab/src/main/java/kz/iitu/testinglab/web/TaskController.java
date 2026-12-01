package kz.iitu.testinglab.web;

import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import kz.iitu.testinglab.task.Task;
import kz.iitu.testinglab.task.TaskService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.util.UriComponentsBuilder;

@RestController
@RequestMapping("/api/tasks")
public class TaskController {

    private final TaskService service;

    public TaskController(TaskService service) {
        this.service = service;
    }

    /** POST /api/tasks -> 201 Created + Location header. */
    @PostMapping
    public ResponseEntity<TaskResponse> create(@Valid @RequestBody CreateTaskRequest request,
                                               UriComponentsBuilder uriBuilder) {
        Task task = service.create(request.title());
        URI location = uriBuilder.path("/api/tasks/{id}").buildAndExpand(task.getId()).toUri();
        return ResponseEntity.created(location).body(TaskResponse.from(task));
    }

    /** GET /api/tasks?page=0&size=20&sort=id&direction=asc[&completed=true] -> 200 with one page. */
    @GetMapping
    public PageResponse<TaskResponse> list(@RequestParam(defaultValue = "0") int page,
                                           @RequestParam(defaultValue = "20") int size,
                                           @RequestParam(defaultValue = "id") String sort,
                                           @RequestParam(defaultValue = "asc") String direction,
                                           @RequestParam(required = false) Boolean completed) {
        return PageResponse.from(service.list(page, size, sort, direction, completed), TaskResponse::from);
    }

    /** GET /api/tasks/search?q=text -> 200 with matching tasks. */
    @GetMapping("/search")
    public List<TaskResponse> search(@RequestParam("q") String text) {
        return service.search(text).stream().map(TaskResponse::from).toList();
    }

    /** GET /api/tasks/{id} -> 200, or 404 when the task does not exist. */
    @GetMapping("/{id}")
    public TaskResponse get(@PathVariable long id) {
        return TaskResponse.from(service.findById(id));
    }

    /** PATCH /api/tasks/{id} with {"completed": true} -> 200 with the updated task. */
    @PatchMapping("/{id}")
    public TaskResponse updateStatus(@PathVariable long id, @Valid @RequestBody UpdateStatusRequest request) {
        return TaskResponse.from(service.updateCompleted(id, request.completed()));
    }

    /** DELETE /api/tasks/{id} -> 204, or 404 when the task does not exist. */
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable long id) {
        service.delete(id);
        return ResponseEntity.noContent().build();
    }
}
