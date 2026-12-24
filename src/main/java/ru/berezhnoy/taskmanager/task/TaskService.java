package ru.berezhnoy.taskmanager.task;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.berezhnoy.taskmanager.common.NotFoundException;
import ru.berezhnoy.taskmanager.user.CurrentUserService;
import ru.berezhnoy.taskmanager.user.User;

import java.time.Instant;

@Service
public class TaskService {

    private final TaskRepository taskRepository;
    private final CurrentUserService currentUserService;

    public TaskService(TaskRepository taskRepository, CurrentUserService currentUserService) {
        this.taskRepository = taskRepository;
        this.currentUserService = currentUserService;
    }

    @Transactional
    public TaskResponse create(TaskCreateRequest request) {
        User owner = currentUserService.requireCurrentUser();
        TaskStatus status = request.status() == null ? TaskStatus.PENDING : request.status();
        Task task = new Task(request.title(), request.description(), request.deadline(), status, owner);
        if (status == TaskStatus.DONE) {
            task.markCompleted(Instant.now());
        }
        return TaskResponse.from(taskRepository.save(task));
    }

    @Transactional(readOnly = true)
    public TaskResponse getById(Long id) {
        User owner = currentUserService.requireCurrentUser();
        Task task = taskRepository.findByIdAndUser_Id(id, owner.getId())
                .orElseThrow(() -> new NotFoundException("Task not found"));
        return TaskResponse.from(task);
    }
}
