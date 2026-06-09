package com.okj.tracker.controller;

import com.okj.tracker.dto.LoginRequest;
import com.okj.tracker.dto.UserDto;
import com.okj.tracker.model.entity.User;
import com.okj.tracker.service.UserService;
import com.okj.tracker.web.SessionKeys;
import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final UserService userService;

    @PostMapping("/login")
    UserDto login(@RequestBody LoginRequest request, HttpSession session) {
        User user = userService.authenticate(request.username(), request.password())
                .orElseThrow(() -> new IllegalArgumentException("用户名或密码错误"));
        session.setAttribute(SessionKeys.CURRENT_USER, user);
        return userService.toDto(user);
    }

    @PostMapping("/logout")
    Map<String, String> logout(HttpSession session) {
        session.invalidate();
        return Map.of("message", "已退出");
    }

    @GetMapping("/me")
    UserDto me(HttpSession session) {
        return userService.toDto(SessionKeys.requireUser(session));
    }
}
