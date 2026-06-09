package com.okj.tracker.controller;

import com.okj.tracker.dto.OperationLogDto;
import com.okj.tracker.dto.DrainageCloudLinkDto;
import com.okj.tracker.dto.DrainageCloudLinkRequest;
import com.okj.tracker.dto.TencentDocsConfigDto;
import com.okj.tracker.dto.TencentDocsConfigRequest;
import com.okj.tracker.model.entity.User;
import com.okj.tracker.model.enums.OperationAction;
import com.okj.tracker.model.enums.UserRole;
import com.okj.tracker.service.OperationLogService;
import com.okj.tracker.service.SystemSettingService;
import com.okj.tracker.web.SessionKeys;
import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/admin")
@RequiredArgsConstructor
public class AdminSettingsController {

    private final SystemSettingService systemSettingService;
    private final OperationLogService operationLogService;

    @GetMapping("/tencent-docs-config")
    TencentDocsConfigDto getTencentConfig(HttpSession session) {
        requireAdmin(session);
        return systemSettingService.getTencentDocsConfig();
    }

    @PutMapping("/tencent-docs-config")
    TencentDocsConfigDto updateTencentConfig(@RequestBody TencentDocsConfigRequest request,
                                             HttpSession session) {
        User admin = requireAdmin(session);
        TencentDocsConfigDto updated = systemSettingService.updateTencentDocsConfig(request);
        operationLogService.log(admin, OperationAction.CONFIG_UPDATE, "TencentDocs", null,
                "更新腾讯文档配置");
        return updated;
    }

    @GetMapping("/drainage-cloud-link")
    DrainageCloudLinkDto getDrainageCloudLink(HttpSession session) {
        requireAdmin(session);
        return systemSettingService.getDrainageCloudLink();
    }

    @PutMapping("/drainage-cloud-link")
    DrainageCloudLinkDto updateDrainageCloudLink(@RequestBody DrainageCloudLinkRequest request,
                                                 HttpSession session) {
        User admin = requireAdmin(session);
        DrainageCloudLinkDto updated = systemSettingService.updateDrainageCloudLink(request);
        operationLogService.log(admin, OperationAction.CONFIG_UPDATE, "DrainageCloud", null,
                updated.configured() ? "更新排水云链接" : "清除排水云链接");
        return updated;
    }

    @GetMapping("/operation-logs")
    List<OperationLogDto> operationLogs(@RequestParam(defaultValue = "100") int limit,
                                        HttpSession session) {
        requireAdmin(session);
        return operationLogService.listRecent(Math.min(limit, 500));
    }

    private User requireAdmin(HttpSession session) {
        User user = SessionKeys.requireUser(session);
        if (user.getRole() != UserRole.ADMIN) {
            throw new IllegalArgumentException("需要管理员权限");
        }
        return user;
    }
}
