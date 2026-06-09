package com.okj.tracker.dto;

public record ProjectDto(
        Long id,
        Long projectTypeId,
        String projectTypeName,
        String name,
        String region,
        String managerName,
        String remark,
        Integer sourceRow
) {}
