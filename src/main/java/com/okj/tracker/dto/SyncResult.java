package com.okj.tracker.dto;

public record SyncResult(int projectsSynced, int tasksSynced, String message) {}
