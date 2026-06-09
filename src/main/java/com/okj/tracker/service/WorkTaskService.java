package com.okj.tracker.service;

import com.okj.tracker.dto.*;
import com.okj.tracker.model.entity.*;
import com.okj.tracker.model.enums.TaskStatus;
import com.okj.tracker.model.enums.OperationAction;
import com.okj.tracker.model.enums.UserRole;
import com.okj.tracker.repository.NotificationRepository;
import com.okj.tracker.repository.WorkTaskRepository;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

@Service
public class WorkTaskService {

    private final WorkTaskRepository workTaskRepository;
    private final NotificationRepository notificationRepository;
    private final ProjectService projectService;
    private final MaterialTypeService materialTypeService;
    private final UserService userService;
    private final TimelinessCalculator timelinessCalculator;
    private final TencentDocsSyncService tencentDocsSyncService;
    private final OperationLogService operationLogService;

    public WorkTaskService(WorkTaskRepository workTaskRepository,
                           NotificationRepository notificationRepository,
                           ProjectService projectService,
                           MaterialTypeService materialTypeService,
                           UserService userService,
                           TimelinessCalculator timelinessCalculator,
                           @Lazy TencentDocsSyncService tencentDocsSyncService,
                           OperationLogService operationLogService) {
        this.workTaskRepository = workTaskRepository;
        this.notificationRepository = notificationRepository;
        this.projectService = projectService;
        this.materialTypeService = materialTypeService;
        this.userService = userService;
        this.timelinessCalculator = timelinessCalculator;
        this.tencentDocsSyncService = tencentDocsSyncService;
        this.operationLogService = operationLogService;
    }

    public List<WorkTaskDto> listPendingForUser(Long userId) {
        return workTaskRepository.findPendingByAssignee(userId).stream()
                .map(this::toDto)
                .toList();
    }

    public List<WorkTaskDto> listCompletedToday(Long userId) {
        return workTaskRepository.findCompletedOnDate(userId, LocalDate.now()).stream()
                .map(this::toDto)
                .toList();
    }

    public List<WorkTaskDto> listAllForOverview() {
        return workTaskRepository.findAllForOverview().stream()
                .map(this::toDto)
                .toList();
    }

    public List<WorkTaskDto> listAssignedByUser(Long assignerId) {
        return workTaskRepository.findByAssigner(assignerId).stream()
                .map(this::toDto)
                .toList();
    }

    @Transactional
    public WorkTaskDto assignTask(User assigner, AssignTaskRequest request) {
        Project project = projectService.getEntity(request.projectId());
        MaterialType materialType = materialTypeService.getEntity(request.materialTypeId());
        User assignee = userService.findById(request.assigneeId())
                .orElseThrow(() -> new IllegalArgumentException("被派发用户不存在"));

        WorkTask task = new WorkTask();
        task.setProject(project);
        task.setMaterialType(materialType);
        task.setAssigner(assigner);
        task.setAssignee(assignee);
        task.setAssignedDate(LocalDate.now());
        task.setPlannedCompletionDate(request.plannedCompletionDate());
        task.setStagnationReason(request.stagnationReason());
        task.setStatus(TaskStatus.IN_PROGRESS);
        applyTimeliness(task);

        WorkTask saved = workTaskRepository.save(task);
        tencentDocsSyncService.pushTaskAsync(saved.getId());
        operationLogService.log(assigner, OperationAction.ASSIGN, "WorkTask", saved.getId(),
                "派发「" + project.getName() + "」-" + materialType.getName() + " → " + assignee.getDisplayName());
        return toDto(saved);
    }

    @Transactional
    public WorkTaskDto completeTask(Long taskId, User currentUser) {
        WorkTask task = workTaskRepository.findById(taskId)
                .orElseThrow(() -> new IllegalArgumentException("任务不存在"));
        if (!task.getAssignee().getId().equals(currentUser.getId())
                && currentUser.getRole() != UserRole.ADMIN) {
            throw new IllegalArgumentException("无权完成此任务");
        }
        task.setStatus(TaskStatus.COMPLETED);
        task.setActualCompletionDate(LocalDate.now());
        task.setRevertReason(null);
        applyTimeliness(task);
        WorkTask saved = workTaskRepository.save(task);
        tencentDocsSyncService.pushTaskAsync(saved.getId());
        operationLogService.log(currentUser, OperationAction.COMPLETE, "WorkTask", saved.getId(),
                "完成「" + task.getProject().getName() + "」-" + task.getMaterialType().getName());
        return toDto(saved);
    }

    @Transactional
    public WorkTaskDto revertTask(Long taskId, User operator, String reason) {
        WorkTask task = workTaskRepository.findById(taskId)
                .orElseThrow(() -> new IllegalArgumentException("任务不存在"));
        if (task.getStatus() != TaskStatus.COMPLETED) {
            throw new IllegalArgumentException("仅已完成任务可打回");
        }
        assertCanManageTask(task, operator);
        task.setStatus(TaskStatus.IN_PROGRESS);
        task.setActualCompletionDate(null);
        task.setRevertReason(reason != null && !reason.isBlank() ? reason.trim() : null);
        applyTimeliness(task);
        WorkTask saved = workTaskRepository.save(task);
        tencentDocsSyncService.pushTaskAsync(saved.getId());
        operationLogService.log(operator, OperationAction.REVERT, "WorkTask", saved.getId(),
                "打回「" + task.getProject().getName() + "」-" + task.getMaterialType().getName()
                        + (reason != null && !reason.isBlank() ? "：" + reason.trim() : ""));
        return toDto(saved);
    }

    @Transactional
    public void deleteTask(Long taskId, User operator) {
        WorkTask task = workTaskRepository.findById(taskId)
                .orElseThrow(() -> new IllegalArgumentException("任务不存在"));
        assertCanManageTask(task, operator);
        String detail = "删除「" + task.getProject().getName() + "」-" + task.getMaterialType().getName();
        notificationRepository.deleteByTaskId(taskId);
        workTaskRepository.delete(task);
        operationLogService.log(operator, OperationAction.DELETE, "WorkTask", taskId, detail);
    }

    @Transactional
    public WorkTask upsertFromTencent(Project project, MaterialType materialType,
                                      User assigner, User assignee,
                                      LocalDate assignedDate, LocalDate plannedDate,
                                      LocalDate actualDate, String stagnationReason,
                                      String recordId) {
        WorkTask task = workTaskRepository.findByTencentRecordId(recordId).orElse(new WorkTask());
        task.setProject(project);
        task.setMaterialType(materialType);
        task.setAssigner(assigner);
        task.setAssignee(assignee);
        task.setAssignedDate(assignedDate);
        task.setPlannedCompletionDate(plannedDate);
        task.setActualCompletionDate(actualDate);
        task.setStagnationReason(stagnationReason);
        task.setTencentRecordId(recordId);
        task.setStatus(actualDate != null ? TaskStatus.COMPLETED : TaskStatus.IN_PROGRESS);
        applyTimeliness(task);
        return workTaskRepository.save(task);
    }

    /** 仅任务分配人或管理员可删除、打回。 */
    private void assertCanManageTask(WorkTask task, User operator) {
        User current = userService.findById(operator.getId())
                .orElseThrow(() -> new IllegalArgumentException("用户不存在"));
        boolean isAssigner = task.getAssigner().getId().equals(current.getId());
        boolean isAdmin = current.getRole() == UserRole.ADMIN;
        if (!isAssigner && !isAdmin) {
            throw new IllegalArgumentException("仅分配人或管理员可删除或打回此任务");
        }
    }

    void applyTimeliness(WorkTask task) {
        TimelinessCalculator.Result result = timelinessCalculator.calculate(
                task.getPlannedCompletionDate(), task.getActualCompletionDate());
        task.setTimelinessStatus(result.status());
        task.setDeviationDays(result.deviationDays());
    }

    WorkTaskDto toDto(WorkTask task) {
        return new WorkTaskDto(
                task.getId(),
                projectService.toDto(task.getProject()),
                materialTypeService.toDto(task.getMaterialType()),
                userService.toDto(task.getAssigner()),
                userService.toDto(task.getAssignee()),
                task.getStatus(),
                task.getStagnationReason(),
                task.getRevertReason(),
                task.getAssignedDate(),
                task.getPlannedCompletionDate(),
                task.getActualCompletionDate(),
                task.getTimelinessStatus(),
                task.getDeviationDays()
        );
    }
}
