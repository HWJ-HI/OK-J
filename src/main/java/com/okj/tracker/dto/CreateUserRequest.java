package com.okj.tracker.dto;

import com.okj.tracker.model.enums.UserRole;

public record CreateUserRequest(
        String username,
        String displayName,
        String password,
        UserRole role
) {}
