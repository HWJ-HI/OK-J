package com.okj.tracker.service;

import com.okj.tracker.dto.CreateUserRequest;
import com.okj.tracker.dto.UpdateProfileRequest;
import com.okj.tracker.dto.UserDto;
import com.okj.tracker.model.entity.User;
import com.okj.tracker.model.enums.UserRole;
import com.okj.tracker.repository.UserRepository;
import com.okj.tracker.repository.NotificationRepository;
import com.okj.tracker.repository.OperationLogRepository;
import com.okj.tracker.repository.WorkTaskRepository;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class UserService {

    private final UserRepository userRepository;
    private final WorkTaskRepository workTaskRepository;
    private final NotificationRepository notificationRepository;
    private final OperationLogRepository operationLogRepository;
    private final com.okj.tracker.config.TrackerProperties trackerProperties;

    @PostConstruct
    void initDefaultUsers() {
        if (userRepository.count() == 0) {
            createUser(trackerProperties.getDefaultAdminUsername(),
                    "系统管理员", trackerProperties.getDefaultAdminPassword(), UserRole.ADMIN);
        }
    }

    @Transactional
    public User createUser(String username, String displayName, String password, UserRole role) {
        if (userRepository.existsByUsername(username)) {
            throw new IllegalArgumentException("用户名已存在: " + username);
        }
        User user = new User();
        user.setUsername(username);
        user.setDisplayName(displayName);
        user.setPasswordHash(hashPassword(password));
        user.setRole(role);
        return userRepository.save(user);
    }

    @Transactional
    public UserDto createUserByAdmin(CreateUserRequest request) {
        UserRole role = request.role() != null ? request.role() : UserRole.USER;
        return toDto(createUser(request.username(), request.displayName(), request.password(), role));
    }

    @Transactional
    public UserDto updateProfile(User current, UpdateProfileRequest request) {
        if (request.username() == null || request.username().isBlank()) {
            throw new IllegalArgumentException("用户名不能为空");
        }
        if (request.displayName() == null || request.displayName().isBlank()) {
            throw new IllegalArgumentException("显示名称不能为空");
        }
        if (userRepository.existsByUsernameAndIdNot(request.username().trim(), current.getId())) {
            throw new IllegalArgumentException("用户名已被占用");
        }

        boolean changingPassword = request.newPassword() != null && !request.newPassword().isBlank();
        if (changingPassword) {
            if (request.oldPassword() == null || request.oldPassword().isBlank()) {
                throw new IllegalArgumentException("修改密码需填写当前密码");
            }
            if (!current.getPasswordHash().equals(hashPassword(request.oldPassword()))) {
                throw new IllegalArgumentException("当前密码不正确");
            }
            if (request.newPassword().length() < 6) {
                throw new IllegalArgumentException("新密码至少 6 位");
            }
            current.setPasswordHash(hashPassword(request.newPassword()));
        }

        current.setUsername(request.username().trim());
        current.setDisplayName(request.displayName().trim());
        return toDto(userRepository.save(current));
    }

    @Transactional
    public void deactivateUser(Long id, User operator) {
        if (operator.getId().equals(id)) {
            throw new IllegalArgumentException("不能停用自己的账号");
        }
        User user = userRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("用户不存在"));
        user.setActive(false);
        userRepository.save(user);
    }

    @Transactional
    public void deleteUserPermanently(Long id, User operator) {
        if (operator.getId().equals(id)) {
            throw new IllegalArgumentException("不能删除自己的账号");
        }
        User user = userRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("用户不存在"));
        for (Long taskId : workTaskRepository.findTaskIdsByUserInvolved(id)) {
            notificationRepository.deleteByTaskId(taskId);
        }
        workTaskRepository.deleteByUserInvolved(id);
        operationLogRepository.deleteByOperatorId(id);
        notificationRepository.deleteByUserId(id);
        userRepository.delete(user);
    }

    @Transactional
    public void resetPasswordByAdmin(Long userId, String newPassword) {
        if (newPassword == null || newPassword.isBlank()) {
            throw new IllegalArgumentException("新密码不能为空");
        }
        if (newPassword.length() < 6) {
            throw new IllegalArgumentException("新密码至少 6 位");
        }
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("用户不存在"));
        user.setPasswordHash(hashPassword(newPassword));
        userRepository.save(user);
    }

    public Optional<User> authenticate(String username, String password) {
        return userRepository.findByUsername(username)
                .filter(User::isActive)
                .filter(u -> u.getPasswordHash().equals(hashPassword(password)));
    }

    public Optional<User> findById(Long id) {
        return userRepository.findById(id);
    }

    public List<UserDto> listActiveUsers() {
        return userRepository.findByActiveTrueOrderByDisplayNameAsc().stream()
                .map(this::toDto)
                .toList();
    }

    public List<UserDto> listAllUsers() {
        return userRepository.findAllByOrderByDisplayNameAsc().stream()
                .map(this::toDto)
                .toList();
    }

    public UserDto toDto(User user) {
        return new UserDto(user.getId(), user.getUsername(), user.getDisplayName(), user.getRole(), user.isActive());
    }

    static String hashPassword(String password) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(password.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 not available", e);
        }
    }
}
