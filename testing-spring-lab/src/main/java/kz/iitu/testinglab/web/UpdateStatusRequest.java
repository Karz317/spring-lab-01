package kz.iitu.testinglab.web;

import jakarta.validation.constraints.NotNull;

public record UpdateStatusRequest(@NotNull(message = "completed is required") Boolean completed) {
}
