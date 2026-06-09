package com.okj.tracker.dto;

public record TencentDocsConfigRequest(
        String token,
        String fileId,
        String workPlanSheetId
) {}
