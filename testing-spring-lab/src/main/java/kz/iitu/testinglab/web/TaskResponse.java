package kz.iitu.testinglab.web;

import java.time.LocalDateTime;
import kz.iitu.testinglab.task.Task;

public record TaskResponse(Long id, String title, boolean completed, LocalDateTime createdAt) {

    public static TaskResponse from(Task task) {
        return new TaskResponse(task.getId(), task.getTitle(), task.isCompleted(), task.getCreatedAt());
    }
}
