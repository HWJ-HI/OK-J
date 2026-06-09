package com.okj.tracker.dto;

import com.okj.tracker.model.enums.OperationAction;

import java.time.Instant;

public record OperationLogDto(
        Long id,
        String operatorName,
        OperationAction action,
        String actionLabel,
        String targetType,
        Long targetId,
        String detail,
        Instant createdAt
) {}
