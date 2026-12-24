package ru.berezhnoy.taskmanager.task;

import java.util.List;

public record TaskPageResponse(
        List<TaskResponse> content,
        int page,
        int size,
        long totalElements
) {
}
