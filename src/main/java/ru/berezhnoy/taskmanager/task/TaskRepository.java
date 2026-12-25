package ru.berezhnoy.taskmanager.task;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.time.Instant;
import java.util.Optional;

public interface TaskRepository extends JpaRepository<Task, Long>, JpaSpecificationExecutor<Task> {

    Optional<Task> findByIdAndUser_Id(Long id, Long userId);

    long countByUser_IdAndStatusAndCompletedAtGreaterThanEqualAndCompletedAtLessThanEqual(
            Long userId,
            TaskStatus status,
            Instant from,
            Instant to
    );
}
