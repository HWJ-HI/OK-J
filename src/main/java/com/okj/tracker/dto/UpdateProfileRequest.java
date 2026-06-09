package com.okj.tracker.dto;

public record UpdateProfileRequest(
        String username,
        String displayName,
        String newPassword,
        String oldPassword
) {}
