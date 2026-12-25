package ru.berezhnoy.taskmanager.task;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import ru.berezhnoy.taskmanager.user.User;

import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

@Entity
@Table(name = "tasks")
public class Task {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String title;

    private String description;

    private LocalDate deadline;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TaskStatus status;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(name = "completed_at")
    private Instant completedAt;

    protected Task() {
    }

    public Task(String title, String description, LocalDate deadline, TaskStatus status, User user) {
        this.title = title;
        this.description = description;
        this.deadline = deadline;
        this.status = status;
        this.user = user;
    }

    public Long getId() {
        return id;
    }

    public String getTitle() {
        return title;
    }

    public String getDescription() {
        return description;
    }

    public LocalDate getDeadline() {
        return deadline;
    }

    public TaskStatus getStatus() {
        return status;
    }

    public User getUser() {
        return user;
    }

    public Instant getCompletedAt() {
        return completedAt;
    }

    public void markCompleted(Instant completedAt) {
        this.completedAt = completedAt.truncatedTo(ChronoUnit.MICROS);
    }

    public void update(String title, String description, LocalDate deadline, TaskStatus status, Instant now) {
        this.title = title;
        this.description = description;
        this.deadline = deadline;
        applyStatus(status, now);
    }

    private void applyStatus(TaskStatus newStatus, Instant now) {
        if (newStatus == TaskStatus.DONE && this.status != TaskStatus.DONE) {
            markCompleted(now);
        } else if (newStatus != TaskStatus.DONE) {
            this.completedAt = null;
        }
        this.status = newStatus;
    }
}
