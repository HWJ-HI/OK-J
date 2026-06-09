package com.okj.tracker.controller;

import com.okj.tracker.dto.*;
import com.okj.tracker.model.entity.User;
import com.okj.tracker.model.enums.UserRole;
import com.okj.tracker.service.*;
import com.okj.tracker.web.SessionKeys;
import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class ApiController {

    private final WorkTaskService workTaskService;
    private final MaterialTypeService materialTypeService;
    private final ProjectService projectService;
    private final UserService userService;
    private final NotificationService notificationService;
    private final TencentDocsSyncService tencentDocsSyncService;
    private final ProjectTypeService projectTypeService;
    private final ProjectSyncService projectSyncService;
    private final OperationLogService operationLogService;
    private final SystemSettingService systemSettingService;

    @GetMapping("/public/drainage-cloud-link")
    DrainageCloudLinkDto drainageCloudLink() {
        return systemSettingService.getDrainageCloudLink();
    }

    @GetMapping("/dashboard/pending")
    List<WorkTaskDto> pending(HttpSession session) {
        User user = SessionKeys.requireUser(session);
        return workTaskService.listPendingForUser(user.getId());
    }

    @GetMapping("/dashboard/completed-today")
    List<WorkTaskDto> completedToday(HttpSession session) {
        User user = SessionKeys.requireUser(session);
        return workTaskService.listCompletedToday(user.getId());
    }

    @GetMapping("/tasks/overview")
    List<WorkTaskDto> overview(HttpSession session) {
        SessionKeys.requireUser(session);
        return workTaskService.listAllForOverview();
    }

    @GetMapping("/tasks/my-assigned")
    List<WorkTaskDto> myAssigned(HttpSession session) {
        User user = SessionKeys.requireUser(session);
        return workTaskService.listAssignedByUser(user.getId());
    }

    @PostMapping("/tasks/{id}/revert")
    WorkTaskDto revert(@PathVariable Long id,
                       @RequestBody(required = false) RevertTaskRequest request,
                       HttpSession session) {
        User operator = requireCurrentUser(session);
        String reason = request != null ? request.reason() : null;
        return workTaskService.revertTask(id, operator, reason);
    }

    @DeleteMapping("/tasks/{id}")
    Map<String, String> deleteTask(@PathVariable Long id, HttpSession session) {
        User operator = requireCurrentUser(session);
        workTaskService.deleteTask(id, operator);
        return Map.of("message", "已删除");
    }

    @PostMapping("/tasks/assign")
    WorkTaskDto assign(@RequestBody AssignTaskRequest request, HttpSession session) {
        User user = SessionKeys.requireUser(session);
        return workTaskService.assignTask(user, request);
    }

    @PostMapping("/tasks/{id}/complete")
    WorkTaskDto complete(@PathVariable Long id, HttpSession session) {
        User user = SessionKeys.requireUser(session);
        return workTaskService.completeTask(id, user);
    }

    @GetMapping("/material-types")
    List<MaterialTypeDto> materialTypes() {
        return materialTypeService.listActive();
    }

    @PostMapping("/material-types")
    MaterialTypeDto createMaterialType(@RequestBody MaterialTypeRequest request, HttpSession session) {
        requireAdmin(session);
        return materialTypeService.create(request);
    }

    @GetMapping("/admin/material-types")
    List<MaterialTypeDto> adminMaterialTypes(HttpSession session) {
        requireAdmin(session);
        return materialTypeService.listActive();
    }

    @DeleteMapping("/material-types/{id}")
    Map<String, String> deleteMaterialType(@PathVariable Long id, HttpSession session) {
        User admin = requireAdminReturn(session);
        materialTypeService.deletePermanently(id);
        operationLogService.log(admin, com.okj.tracker.model.enums.OperationAction.DELETE,
                "MaterialType", id, "删除资料类型");
        return Map.of("message", "已删除");
    }

    @GetMapping("/projects/search")
    List<ProjectDto> searchProjects(@RequestParam Long projectTypeId,
                                    @RequestParam(required = false, defaultValue = "") String keyword,
                                    HttpSession session) {
        SessionKeys.requireUser(session);
        return projectSyncService.searchProjects(projectTypeId, keyword);
    }

    @GetMapping("/projects")
    List<ProjectDto> projects(@RequestParam(required = false) Long projectTypeId) {
        if (projectTypeId != null) {
            return projectService.listByType(projectTypeId);
        }
        return projectService.listAll();
    }

    @GetMapping("/project-types")
    List<ProjectTypeDto> projectTypes() {
        return projectTypeService.listActive();
    }

    @GetMapping("/admin/project-types")
    List<ProjectTypeDto> allProjectTypes(HttpSession session) {
        requireAdmin(session);
        return projectTypeService.listAll();
    }

    @PostMapping("/admin/project-types")
    ProjectTypeDto createProjectType(@RequestBody ProjectTypeRequest request, HttpSession session) {
        requireAdmin(session);
        return projectTypeService.create(request);
    }

    @PutMapping("/admin/project-types/{id}")
    ProjectTypeDto updateProjectType(@PathVariable Long id, @RequestBody ProjectTypeRequest request,
                                     HttpSession session) {
        requireAdmin(session);
        return projectTypeService.update(id, request);
    }

    @DeleteMapping("/admin/project-types/{id}")
    Map<String, String> deleteProjectType(@PathVariable Long id, HttpSession session) {
        User admin = requireAdminReturn(session);
        projectTypeService.deactivate(id);
        operationLogService.log(admin, com.okj.tracker.model.enums.OperationAction.DELETE,
                "ProjectType", id, "删除项目类型");
        return Map.of("message", "已删除");
    }

    @PostMapping("/project-types/{id}/sync")
    ProjectSyncResult syncProjects(@PathVariable Long id, HttpSession session) {
        User user = SessionKeys.requireUser(session);
        ProjectSyncResult result = projectSyncService.syncNewProjects(id);
        operationLogService.log(user, com.okj.tracker.model.enums.OperationAction.SYNC_PROJECT,
                "ProjectType", id, result.message());
        return result;
    }

    @PostMapping("/project-types/sync-all")
    List<ProjectSyncResult> syncAllProjects(HttpSession session) {
        SessionKeys.requireUser(session);
        return projectSyncService.syncAllTypes();
    }

    @GetMapping("/users")
    List<UserDto> users(HttpSession session) {
        SessionKeys.requireUser(session);
        return userService.listActiveUsers();
    }

    @GetMapping("/notifications")
    List<NotificationDto> notifications(HttpSession session) {
        User user = SessionKeys.requireUser(session);
        return notificationService.listUnread(user.getId());
    }

    @PostMapping("/notifications/{id}/read")
    Map<String, String> markNotificationRead(@PathVariable Long id, HttpSession session) {
        User user = SessionKeys.requireUser(session);
        notificationService.markRead(id, user.getId());
        return Map.of("message", "ok");
    }

    @PostMapping("/sync/tencent-docs")
    SyncResult sync(HttpSession session) {
        User admin = requireAdminReturn(session);
        SyncResult result = tencentDocsSyncService.syncFromTencentDocs();
        operationLogService.log(admin, com.okj.tracker.model.enums.OperationAction.SYNC_DOCS,
                "TencentDocs", null, result.message());
        return result;
    }

    private User requireAdminReturn(HttpSession session) {
        User user = SessionKeys.requireUser(session);
        if (user.getRole() != UserRole.ADMIN) {
            throw new IllegalArgumentException("需要管理员权限");
        }
        return user;
    }

    private User requireCurrentUser(HttpSession session) {
        User sessionUser = SessionKeys.requireUser(session);
        return userService.findById(sessionUser.getId())
                .orElseThrow(() -> new IllegalArgumentException("用户不存在"));
    }

    private void requireAdmin(HttpSession session) {
        requireAdminReturn(session);
    }
}
