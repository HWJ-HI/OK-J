package com.okj.tracker.controller;

import com.okj.tracker.dto.AdminResetPasswordRequest;
import com.okj.tracker.dto.CreateUserRequest;
import com.okj.tracker.dto.UpdateProfileRequest;
import com.okj.tracker.dto.UserDto;
import com.okj.tracker.model.entity.User;
import com.okj.tracker.model.enums.UserRole;
import com.okj.tracker.model.enums.OperationAction;
import com.okj.tracker.service.OperationLogService;
import com.okj.tracker.service.UserService;
import com.okj.tracker.web.SessionKeys;
import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequiredArgsConstructor
public class AccountController {

    private final UserService userService;
    private final OperationLogService operationLogService;

    @PutMapping("/api/account/profile")
    UserDto updateProfile(@RequestBody UpdateProfileRequest request, HttpSession session) {
        User user = SessionKeys.requireUser(session);
        UserDto updated = userService.updateProfile(user, request);
        userService.findById(user.getId()).ifPresent(u -> session.setAttribute(SessionKeys.CURRENT_USER, u));
        return updated;
    }

    @GetMapping("/api/admin/users")
    List<UserDto> listUsers(HttpSession session) {
        requireAdmin(session);
        return userService.listAllUsers();
    }

    @PostMapping("/api/admin/users")
    UserDto createUser(@RequestBody CreateUserRequest request, HttpSession session) {
        User admin = requireAdmin(session);
        UserDto created = userService.createUserByAdmin(request);
        operationLogService.log(admin, OperationAction.USER_CREATE, "User", created.id(),
                "创建账号 " + created.displayName() + "（" + created.username() + "）");
        return created;
    }

    @PostMapping("/api/admin/users/{id}/deactivate")
    Map<String, String> deactivateUser(@PathVariable Long id, HttpSession session) {
        User operator = requireAdmin(session);
        userService.deactivateUser(id, operator);
        operationLogService.log(operator, OperationAction.USER_DEACTIVATE, "User", id, "停用账号");
        return Map.of("message", "已停用");
    }

    @PutMapping("/api/admin/users/{id}/password")
    Map<String, String> resetUserPassword(@PathVariable Long id,
                                          @RequestBody AdminResetPasswordRequest request,
                                          HttpSession session) {
        User operator = requireAdmin(session);
        User target = userService.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("用户不存在"));
        userService.resetPasswordByAdmin(id, request.newPassword());
        operationLogService.log(operator, OperationAction.USER_PASSWORD_RESET, "User", id,
                "重置「" + target.getDisplayName() + "」（" + target.getUsername() + "）的密码");
        return Map.of("message", "密码已更新");
    }

    @DeleteMapping("/api/admin/users/{id}")
    Map<String, String> deleteUser(@PathVariable Long id, HttpSession session) {
        User operator = requireAdmin(session);
        userService.deleteUserPermanently(id, operator);
        operationLogService.log(operator, OperationAction.USER_DELETE, "User", id, "永久删除账号");
        return Map.of("message", "已删除");
    }

    private User requireAdmin(HttpSession session) {
        User user = SessionKeys.requireUser(session);
        if (user.getRole() != UserRole.ADMIN) {
            throw new IllegalArgumentException("需要管理员权限");
        }
        return user;
    }
}
