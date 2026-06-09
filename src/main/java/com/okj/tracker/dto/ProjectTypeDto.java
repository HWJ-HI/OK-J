package com.okj.tracker.dto;

public record ProjectTypeDto(
        Long id,
        String name,
        String fileId,
        String sheetId,
        String nameColumn,
        int startRow,
        int maxRows,
        int sortOrder,
        boolean active
) {}
