package com.okj.tracker.service;

import com.okj.tracker.client.TencentDocsClient;
import com.okj.tracker.config.TencentDocsProperties;
import com.okj.tracker.dto.ProjectDto;
import com.okj.tracker.dto.ProjectSyncResult;
import com.okj.tracker.model.entity.ProjectType;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
public class ProjectSyncService {

    private final TencentDocsClient tencentDocsClient;
    private final TencentDocsProperties properties;
    private final SystemSettingService systemSettingService;
    private final ProjectTypeService projectTypeService;
    private final ProjectService projectService;

    @Transactional
    public ProjectSyncResult syncNewProjects(Long projectTypeId) {
        ProjectType type = projectTypeService.getEntity(projectTypeId);
        if (!type.isActive()) {
            throw new IllegalArgumentException("项目类型已停用");
        }
        if (type.getSheetId() == null || type.getSheetId().isBlank()) {
            throw new IllegalArgumentException("请先在管理后台配置「" + type.getName() + "」的子表 ID（tab=）");
        }

        String fileId = resolveFileId(type);
        if (fileId == null || fileId.isBlank()) {
            throw new IllegalArgumentException("请配置腾讯文档 Token 和 file-id（全局或项目类型单独配置）");
        }

        String sheetId = type.getSheetId();
        List<String> names = tencentDocsClient.readColumnValues(
                fileId, sheetId, type.getNameColumn(), type.getStartRow(), type.getMaxRows());

        if (names.isEmpty()) {
            var resolved = tencentDocsClient.resolveSheetIdByName(fileId, type.getName());
            if (resolved.isPresent() && !resolved.get().equals(sheetId)) {
                sheetId = resolved.get();
                names = tencentDocsClient.readColumnValues(
                        fileId, sheetId, type.getNameColumn(), type.getStartRow(), type.getMaxRows());
            }
        }

        if (names.isEmpty()) {
            var sheets = tencentDocsClient.listSheets(fileId);
            String sheetHint = sheets.isEmpty()
                    ? ""
                    : "；文档中的子表：" + sheets.stream()
                    .map(s -> s.name() + "(" + s.id() + ")")
                    .reduce((a, b) -> a + "、" + b).orElse("");
            return new ProjectSyncResult(0, 0,
                    projectService.listByType(projectTypeId).size(),
                    List.of(), "未从在线文档读取到项目名称，请检查子表 ID（"
                    + type.getSheetId() + "）、列 " + type.getNameColumn()
                    + " 及起始行 " + type.getStartRow()
                    + "。子表 ID 需与 API 返回一致（可与浏览器 tab= 不同，建议填「"
                    + type.getName() + "」对应的 ID）" + sheetHint);
        }

        return projectService.importNewFromSheet(type, names);
    }

    @Transactional
    public List<ProjectSyncResult> syncAllTypes() {
        List<ProjectSyncResult> results = new ArrayList<>();
        for (var type : projectTypeService.listActive()) {
            if (type.sheetId() == null || type.sheetId().isBlank()) {
                continue;
            }
            try {
                ProjectSyncResult r = syncNewProjects(type.id());
                results.add(new ProjectSyncResult(
                        r.addedCount(), r.totalInSheet(), r.existingCount(), r.addedNames(),
                        type.name() + "：" + r.message()));
            } catch (Exception e) {
                results.add(new ProjectSyncResult(0, 0, 0, List.of(),
                        type.name() + " 同步失败: " + e.getMessage()));
            }
        }
        return results;
    }

    @Transactional
    public List<ProjectDto> searchProjects(Long projectTypeId, String keyword) {
        projectTypeService.getEntity(projectTypeId);
        String q = keyword == null ? "" : keyword.trim();
        if (q.isEmpty()) {
            return projectService.listByType(projectTypeId);
        }
        return projectService.searchByTypeAndKeyword(projectTypeId, q);
    }

    private String resolveFileId(ProjectType type) {
        if (type.getFileId() != null && !type.getFileId().isBlank()) {
            return type.getFileId();
        }
        return systemSettingService.getEffectiveFileId();
    }
}
