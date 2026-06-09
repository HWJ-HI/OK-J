package com.okj.tracker.dto;

import java.util.List;

public record ProjectSyncResult(
        int addedCount,
        int totalInSheet,
        int existingCount,
        List<String> addedNames,
        String message
) {}
