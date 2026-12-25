package ru.berezhnoy.taskmanager.task;

import org.junit.jupiter.api.Test;
import ru.berezhnoy.taskmanager.user.Role;
import ru.berezhnoy.taskmanager.user.User;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

class TaskTest {

    @Test
    void storesCompletionTimeAtMicrosecondPrecision() {
        User owner = new User("owner", "owner@example.com", "fixture", Role.USER);
        Task task = new Task("Task", null, null, TaskStatus.DONE, owner);
        Instant completionTime = Instant.parse("2026-12-24T21:05:28.319022266Z");
        Instant storedCompletionTime = Instant.parse("2026-12-24T21:05:28.319022Z");

        task.markCompleted(completionTime);
        assertThat(task.getCompletedAt()).isEqualTo(storedCompletionTime);

        task.update("Task", null, null, TaskStatus.PENDING, completionTime);
        task.update("Task", null, null, TaskStatus.DONE, completionTime);
        assertThat(task.getCompletedAt()).isEqualTo(storedCompletionTime);
    }
}
