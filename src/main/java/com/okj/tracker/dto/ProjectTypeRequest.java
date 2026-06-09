package com.okj.tracker.dto;

public record ProjectTypeRequest(
        String name,
        String fileId,
        String sheetId,
        String nameColumn,
        Integer startRow,
        Integer maxRows,
        Integer sortOrder
) {}
