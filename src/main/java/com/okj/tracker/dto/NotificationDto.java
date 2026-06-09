package com.okj.tracker.dto;

public record NotificationDto(Long id, String title, String message, boolean read, Long taskId) {}
