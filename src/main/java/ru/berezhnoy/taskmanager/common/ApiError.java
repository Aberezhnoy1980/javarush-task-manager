package ru.berezhnoy.taskmanager.common;

public record ApiError(int status, String message) {
}
