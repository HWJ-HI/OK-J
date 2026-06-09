package com.okj.tracker.dto;

import com.okj.tracker.model.enums.TaskStatus;
import com.okj.tracker.model.enums.TimelinessStatus;

import java.time.LocalDate;

public record WorkTaskDto(
        Long id,
        ProjectDto project,
        MaterialTypeDto materialType,
        UserDto assigner,
        UserDto assignee,
        TaskStatus status,
        String stagnationReason,
        String revertReason,
        LocalDate assignedDate,
        LocalDate plannedCompletionDate,
        LocalDate actualCompletionDate,
        TimelinessStatus timelinessStatus,
        Integer deviationDays
) {}
