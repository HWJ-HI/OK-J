package com.okj.tracker.dto;

public record TencentDocsConfigDto(
        String token,
        boolean tokenConfigured,
        String fileId,
        String workPlanSheetId
) {}
