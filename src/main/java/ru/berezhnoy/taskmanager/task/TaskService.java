package ru.berezhnoy.taskmanager.task;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.berezhnoy.taskmanager.common.InvalidRequestException;
import ru.berezhnoy.taskmanager.common.NotFoundException;
import ru.berezhnoy.taskmanager.user.CurrentUserService;
import ru.berezhnoy.taskmanager.user.Role;
import ru.berezhnoy.taskmanager.user.User;

import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Locale;
import java.util.Set;

@Service
public class TaskService {

    static final int DEFAULT_PAGE_SIZE = 20;
    static final int MAX_PAGE_SIZE = 100;
    private static final Set<String> SORT_FIELDS = Set.of("deadline", "status");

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
        User current = currentUserService.requireCurrentUser();
        Task task = current.getRole() == Role.ADMIN
                ? taskRepository.findById(id).orElseThrow(() -> new NotFoundException("Task not found"))
                : requireOwnedTask(id, current.getId());
        return TaskResponse.from(task);
    }

    @Transactional(readOnly = true)
    public TaskPageResponse list(
            TaskStatus status,
            LocalDate deadlineFrom,
            LocalDate deadlineTo,
            String sort,
            Integer page,
            Integer size
    ) {
        if (deadlineFrom != null && deadlineTo != null && deadlineFrom.isAfter(deadlineTo)) {
            throw new InvalidRequestException("Invalid deadline range");
        }
        User owner = currentUserService.requireCurrentUser();
        int pageNumber = page == null ? 0 : page;
        int pageSize = size == null ? DEFAULT_PAGE_SIZE : size;
        if (pageNumber < 0 || pageSize < 1) {
            throw new InvalidRequestException("Invalid page");
        }
        pageSize = Math.min(pageSize, MAX_PAGE_SIZE);
        long offset = (long) pageNumber * pageSize;
        if (offset > Integer.MAX_VALUE) {
            throw new InvalidRequestException("Invalid page");
        }

        Specification<Task> spec = TaskSpecifications.ownedBy(owner.getId())
                .and(TaskSpecifications.hasStatus(status))
                .and(TaskSpecifications.deadlineFrom(deadlineFrom))
                .and(TaskSpecifications.deadlineTo(deadlineTo));
        Page<Task> result = taskRepository.findAll(spec, PageRequest.of(pageNumber, pageSize, parseSort(sort)));
        return new TaskPageResponse(
                result.getContent().stream().map(TaskResponse::from).toList(),
                result.getNumber(),
                result.getSize(),
                result.getTotalElements()
        );
    }

    @Transactional
    public TaskResponse update(Long id, TaskUpdateRequest request) {
        User owner = currentUserService.requireCurrentUser();
        Task task = requireOwnedTask(id, owner.getId());
        task.update(request.title(), request.description(), request.deadline(), request.status(), Instant.now());
        return TaskResponse.from(task);
    }

    @Transactional
    public void delete(Long id) {
        User owner = currentUserService.requireCurrentUser();
        Task task = requireOwnedTask(id, owner.getId());
        taskRepository.delete(task);
    }

    @Transactional(readOnly = true)
    public TaskStatsResponse stats(String period) {
        if (period == null || !"week".equals(period)) {
            throw new InvalidRequestException("Unsupported period");
        }
        User owner = currentUserService.requireCurrentUser();
        Instant now = Instant.now();
        Instant from = now.minus(7, ChronoUnit.DAYS);
        long completed = taskRepository.countByUser_IdAndStatusAndCompletedAtGreaterThanEqualAndCompletedAtLessThanEqual(
                owner.getId(),
                TaskStatus.DONE,
                from,
                now
        );
        return new TaskStatsResponse("week", completed);
    }

    private Task requireOwnedTask(Long id, Long ownerId) {
        return taskRepository.findByIdAndUser_Id(id, ownerId)
                .orElseThrow(() -> new NotFoundException("Task not found"));
    }

    private Sort parseSort(String sort) {
        if (sort == null || sort.isBlank()) {
            return Sort.by(Sort.Direction.ASC, "id");
        }
        String[] parts = sort.split(",", 2);
        String field = parts[0].trim().toLowerCase(Locale.ROOT);
        if (!SORT_FIELDS.contains(field)) {
            throw new InvalidRequestException("Unsupported sort");
        }
        Sort.Direction direction = Sort.Direction.ASC;
        if (parts.length == 2) {
            String rawDirection = parts[1].trim().toLowerCase(Locale.ROOT);
            if ("desc".equals(rawDirection)) {
                direction = Sort.Direction.DESC;
            } else if (!"asc".equals(rawDirection)) {
                throw new InvalidRequestException("Unsupported sort");
            }
        }
        return Sort.by(direction, field).and(Sort.by(Sort.Direction.ASC, "id"));
    }
}
