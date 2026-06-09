package com.okj.tracker.service;

import com.okj.tracker.client.TencentDocsClient;
import com.okj.tracker.config.TencentDocsProperties;
import com.okj.tracker.dto.SyncResult;
import com.okj.tracker.model.entity.MaterialType;
import com.okj.tracker.model.entity.Project;
import com.okj.tracker.model.entity.User;
import com.okj.tracker.model.entity.WorkTask;
import com.okj.tracker.model.enums.TimelinessStatus;
import com.okj.tracker.repository.MaterialTypeRepository;
import com.okj.tracker.repository.UserRepository;
import com.okj.tracker.repository.WorkTaskRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class TencentDocsSyncService {

    private static final DateTimeFormatter[] DATE_FORMATS = {
            DateTimeFormatter.ofPattern("yyyy-MM-dd"),
            DateTimeFormatter.ofPattern("yyyy/MM/dd"),
            DateTimeFormatter.ofPattern("yyyy/M/d")
    };

    private final TencentDocsClient tencentDocsClient;
    private final TencentDocsProperties properties;
    private final SystemSettingService systemSettingService;
    private final OperationLogService operationLogService;
    private final ProjectService projectService;
    private final WorkTaskService workTaskService;
    private final MaterialTypeRepository materialTypeRepository;
    private final UserRepository userRepository;
    private final WorkTaskRepository workTaskRepository;

    @Scheduled(cron = "${tencent-docs.sync-cron:0 */30 * * * *}")
    @Transactional
    public void scheduledSync() {
        if (systemSettingService.isSyncConfigured()) {
            syncFromTencentDocs();
        }
    }

    @Transactional
    public SyncResult syncFromTencentDocs() {
        if (!systemSettingService.isSyncConfigured()) {
            return new SyncResult(0, 0, "请在管理后台或 application.yml 中配置腾讯文档 Token 与 file-id");
        }

        int projectsSynced = syncProjects();
        int tasksSynced = syncWorkPlanTasks();
        return new SyncResult(projectsSynced, tasksSynced,
                "同步完成：项目 " + projectsSynced + " 条，任务 " + tasksSynced + " 条");
    }

    private int syncProjects() {
        String sheetId = properties.getProjectSheetId();
        if (sheetId == null || sheetId.isBlank()) {
            return 0;
        }
        List<TencentDocsClient.SheetRecord> records = tencentDocsClient.listRecords(sheetId);
        int count = 0;
        for (TencentDocsClient.SheetRecord record : records) {
            Map<String, Object> v = record.values();
            String name = str(v, "项目名称");
            if (name == null || name.isBlank()) {
                continue;
            }
            projectService.upsertFromTencent(
                    name,
                    str(v, "区域"),
                    str(v, "负责人"),
                    str(v, "备注"),
                    record.recordId(),
                    sheetId
            );
            count++;
        }
        return count;
    }

    private int syncWorkPlanTasks() {
        String sheetId = systemSettingService.getEffectiveWorkPlanSheetId();
        if (sheetId == null || sheetId.isBlank()) {
            return 0;
        }
        List<TencentDocsClient.SheetRecord> records = tencentDocsClient.listRecords(sheetId);
        int count = 0;
        for (TencentDocsClient.SheetRecord record : records) {
            Map<String, Object> v = record.values();
            String projectName = str(v, "项目名称");
            String materialName = str(v, "资料类型");
            if (projectName == null || materialName == null) {
                continue;
            }

            Project project = projectService.listAll().stream()
                    .filter(p -> p.name().equals(projectName))
                    .findFirst()
                    .map(p -> projectService.getEntity(p.id()))
                    .orElseGet(() -> projectService.upsertFromTencent(
                            projectName, null, null, null, record.recordId() + "_proj", sheetId));

            MaterialType materialType = materialTypeRepository.findByName(materialName)
                    .orElseGet(() -> {
                        MaterialType mt = new MaterialType();
                        mt.setName(materialName);
                        return materialTypeRepository.save(mt);
                    });

            User assigner = findOrCreateUser(str(v, "任务分配人"));
            User assignee = findOrCreateUser(str(v, "编制人"));

            workTaskService.upsertFromTencent(
                    project,
                    materialType,
                    assigner,
                    assignee,
                    parseDate(str(v, "分配日期")),
                    parseDate(str(v, "计划完成日期")),
                    parseDate(str(v, "实际完成日期")),
                    str(v, "当前进度停滞原因"),
                    record.recordId()
            );
            count++;
        }
        return count;
    }

    @Async
    public void pushTaskAsync(Long taskId) {
        if (!properties.isSyncConfigured()) {
            return;
        }
        workTaskRepository.findById(taskId).ifPresent(this::pushTaskToTencent);
    }

    void pushTaskToTencent(WorkTask task) {
        String sheetId = systemSettingService.getEffectiveWorkPlanSheetId();
        if (sheetId == null || sheetId.isBlank()) {
            return;
        }

        Map<String, Object> values = new HashMap<>();
        values.put("任务分配人", textCell(task.getAssigner().getDisplayName()));
        values.put("编制人", textCell(task.getAssignee().getDisplayName()));
        values.put("项目名称", textCell(task.getProject().getName()));
        values.put("资料类型", textCell(task.getMaterialType().getName()));
        values.put("资料完成情况", textCell(task.getStatus().name()));
        values.put("分配日期", dateCell(task.getAssignedDate()));
        values.put("计划完成日期", dateCell(task.getPlannedCompletionDate()));
        values.put("实际完成日期", dateCell(task.getActualCompletionDate()));
        values.put("时效偏差", textCell(timelinessLabel(task.getTimelinessStatus())));
        values.put("偏差天数", task.getDeviationDays() != null ? task.getDeviationDays() : 0);
        if (task.getStagnationReason() != null) {
            values.put("当前进度停滞原因", textCell(task.getStagnationReason()));
        }

        if (task.getTencentRecordId() != null) {
            tencentDocsClient.updateRecord(sheetId, task.getTencentRecordId(), values);
        } else {
            String recordId = tencentDocsClient.addRecord(sheetId, values);
            if (recordId != null) {
                task.setTencentRecordId(recordId);
                workTaskRepository.save(task);
            }
        }
    }

    private User findOrCreateUser(String displayName) {
        if (displayName == null || displayName.isBlank()) {
            return userRepository.findByUsername("user1").orElseThrow();
        }
        return userRepository.findByActiveTrueOrderByDisplayNameAsc().stream()
                .filter(u -> displayName.equals(u.getDisplayName()))
                .findFirst()
                .orElseGet(() -> {
                    String username = "sync_" + displayName.hashCode();
                    User user = new User();
                    user.setUsername(username);
                    user.setDisplayName(displayName);
                    user.setPasswordHash(UserService.hashPassword("changeme"));
                    return userRepository.save(user);
                });
    }

    private static String str(Map<String, Object> values, String key) {
        Object val = values.get(key);
        return val != null ? val.toString().trim() : null;
    }

    private static LocalDate parseDate(String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        for (DateTimeFormatter fmt : DATE_FORMATS) {
            try {
                return LocalDate.parse(text.trim(), fmt);
            } catch (DateTimeParseException ignored) {
            }
        }
        return null;
    }

    private static List<Map<String, String>> textCell(String text) {
        return List.of(Map.of("type", "text", "text", text != null ? text : ""));
    }

    private static String dateCell(LocalDate date) {
        return date != null ? date.toString() : "";
    }

    private static String timelinessLabel(TimelinessStatus status) {
        return switch (status) {
            case OVERDUE -> "逾期";
            case ON_TIME -> "按期";
            case AHEAD -> "提前";
            case PENDING -> "进行中";
        };
    }
}
