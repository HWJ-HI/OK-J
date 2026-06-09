package com.okj.tracker.dto;

import java.time.LocalDate;

public record AssignTaskRequest(
        Long projectId,
        Long materialTypeId,
        Long assigneeId,
        LocalDate plannedCompletionDate,
        String stagnationReason
) {}
