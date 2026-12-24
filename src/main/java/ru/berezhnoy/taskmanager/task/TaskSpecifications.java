package ru.berezhnoy.taskmanager.task;

import org.springframework.data.jpa.domain.Specification;

import java.time.LocalDate;

final class TaskSpecifications {

    private TaskSpecifications() {
    }

    static Specification<Task> ownedBy(Long userId) {
        return (root, query, cb) -> cb.equal(root.get("user").get("id"), userId);
    }

    static Specification<Task> hasStatus(TaskStatus status) {
        return (root, query, cb) -> status == null ? cb.conjunction() : cb.equal(root.get("status"), status);
    }

    static Specification<Task> deadlineFrom(LocalDate deadlineFrom) {
        return (root, query, cb) -> deadlineFrom == null
                ? cb.conjunction()
                : cb.greaterThanOrEqualTo(root.get("deadline"), deadlineFrom);
    }

    static Specification<Task> deadlineTo(LocalDate deadlineTo) {
        return (root, query, cb) -> deadlineTo == null
                ? cb.conjunction()
                : cb.lessThanOrEqualTo(root.get("deadline"), deadlineTo);
    }
}
