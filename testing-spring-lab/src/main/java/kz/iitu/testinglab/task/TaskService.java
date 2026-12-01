package kz.iitu.testinglab.task;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Set;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class TaskService {

    static final Set<String> SORTABLE_FIELDS = Set.of("id", "title", "completed", "createdAt");
    static final int MAX_PAGE_SIZE = 100;

    private final TaskRepository repository;
    private final Clock clock;

    public TaskService(TaskRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    @Transactional
    public Task create(String title) {
        if (title == null || title.isBlank()) {
            throw new IllegalArgumentException("Task title must not be blank");
        }
        // Seconds precision: identical values in H2 and PostgreSQL after a round trip.
        LocalDateTime createdAt = LocalDateTime.now(clock).truncatedTo(ChronoUnit.SECONDS);
        return repository.save(new Task(title.strip(), createdAt));
    }

    public Task findById(long id) {
        return repository.findById(id).orElseThrow(() -> new TaskNotFoundException(id));
    }

    public Page<Task> list(int page, int size, String sort, String direction, Boolean completed) {
        if (page < 0) {
            throw new InvalidPageRequestException("page must be 0 or greater");
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new InvalidPageRequestException("size must be between 1 and " + MAX_PAGE_SIZE);
        }
        if (!SORTABLE_FIELDS.contains(sort)) {
            throw new InvalidPageRequestException("sort must be one of id, title, completed, createdAt");
        }
        Sort.Direction sortDirection = Sort.Direction.fromOptionalString(direction)
                .orElseThrow(() -> new InvalidPageRequestException("direction must be asc or desc"));

        Sort order = Sort.by(sortDirection, sort);
        if (!"id".equals(sort)) {
            order = order.and(Sort.by("id")); // stable order for equal values
        }
        Pageable pageable = PageRequest.of(page, size, order);
        return completed == null
                ? repository.findAll(pageable)
                : repository.findByCompleted(completed, pageable);
    }

    public List<Task> search(String text) {
        if (text == null || text.isBlank()) {
            throw new IllegalArgumentException("Search text must not be blank");
        }
        return repository.searchByTitle(text.strip());
    }

    @Transactional
    public Task updateCompleted(long id, boolean completed) {
        Task task = findById(id);
        if (task.isCompleted() == completed) {
            return task; // already in the requested state: nothing to write
        }
        task.setCompleted(completed);
        return repository.save(task);
    }

    @Transactional
    public void delete(long id) {
        if (!repository.existsById(id)) {
            throw new TaskNotFoundException(id);
        }
        repository.deleteById(id);
    }
}
