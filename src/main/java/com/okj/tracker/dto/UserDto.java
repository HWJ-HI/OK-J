package com.okj.tracker.dto;

import com.okj.tracker.model.enums.UserRole;

public record UserDto(Long id, String username, String displayName, UserRole role, boolean active) {}
