package kz.iitu.testinglab.web;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import kz.iitu.testinglab.task.Task;

public record CreateTaskRequest(
        @NotBlank(message = "title must not be blank")
        @Size(max = Task.MAX_TITLE_LENGTH, message = "title must be at most 100 characters")
        String title) {
}
