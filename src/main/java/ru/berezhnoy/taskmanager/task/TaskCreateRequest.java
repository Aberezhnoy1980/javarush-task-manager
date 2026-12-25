package ru.berezhnoy.taskmanager.task;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

public record TaskCreateRequest(
        @NotBlank @Size(max = 255) String title,
        String description,
        LocalDate deadline,
        TaskStatus status
) {
}
