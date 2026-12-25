package ru.berezhnoy.taskmanager.task;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Transactional;
import ru.berezhnoy.taskmanager.TaskManagerIntegrationTest;
import ru.berezhnoy.taskmanager.user.Role;
import ru.berezhnoy.taskmanager.user.User;
import ru.berezhnoy.taskmanager.user.UserRepository;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

@TaskManagerIntegrationTest
@Transactional
class TaskRepositoryTest {

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private TaskRepository taskRepository;

    @Test
    void findsTaskOnlyForOwner() {
        User owner = userRepository.save(new User("owner", "owner@example.com", "hash-owner", Role.USER));
        User other = userRepository.save(new User("other", "other@example.com", "hash-other", Role.USER));
        Task task = taskRepository.save(new Task(
                "Write report",
                "Stage 1",
                LocalDate.of(2026, 12, 25),
                TaskStatus.PENDING,
                owner
        ));

        assertThat(userRepository.findByUsername("owner")).isPresent();
        assertThat(taskRepository.findByIdAndUser_Id(task.getId(), owner.getId())).isPresent();
        assertThat(taskRepository.findByIdAndUser_Id(task.getId(), other.getId())).isEmpty();
    }
}
