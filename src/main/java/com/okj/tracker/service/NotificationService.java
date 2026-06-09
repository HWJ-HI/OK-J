package com.okj.tracker.service;

import com.okj.tracker.config.TencentDocsProperties;
import com.okj.tracker.dto.NotificationDto;
import com.okj.tracker.model.entity.Notification;
import com.okj.tracker.model.entity.User;
import com.okj.tracker.model.entity.WorkTask;
import com.okj.tracker.repository.NotificationRepository;
import com.okj.tracker.repository.WorkTaskRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

@Service
@RequiredArgsConstructor
public class NotificationService {

    private final NotificationRepository notificationRepository;
    private final WorkTaskRepository workTaskRepository;
    private final TencentDocsProperties tencentDocsProperties;

    public List<NotificationDto> listUnread(Long userId) {
        return notificationRepository.findByUserIdAndReadFalseOrderByCreatedAtDesc(userId).stream()
                .map(this::toDto)
                .toList();
    }

    @Transactional
    public void markRead(Long notificationId, Long userId) {
        notificationRepository.findById(notificationId).ifPresent(n -> {
            if (n.getUser().getId().equals(userId)) {
                n.setRead(true);
                notificationRepository.save(n);
            }
        });
    }

    @Transactional
    public void createOverdueWarning(User user, WorkTask task, long daysUntilDue) {
        String title = daysUntilDue <= 0 ? "任务已逾期" : "任务即将逾期";
        String message = String.format("%s - %s，计划完成：%s%s",
                task.getProject().getName(),
                task.getMaterialType().getName(),
                task.getPlannedCompletionDate(),
                daysUntilDue <= 0 ? "（已逾期）" : "（剩余 " + daysUntilDue + " 天）");

        boolean exists = notificationRepository.findByUserIdAndReadFalseOrderByCreatedAtDesc(user.getId())
                .stream()
                .anyMatch(n -> n.getTask() != null && n.getTask().getId().equals(task.getId()));
        if (exists) {
            return;
        }

        Notification notification = new Notification();
        notification.setUser(user);
        notification.setTask(task);
        notification.setTitle(title);
        notification.setMessage(message);
        notificationRepository.save(notification);
    }

    @Scheduled(cron = "0 0 9 * * *")
    @Transactional
    public void scanUpcomingOverdue() {
        LocalDate today = LocalDate.now();
        LocalDate warningEnd = today.plusDays(tencentDocsProperties.getOverdueWarningDays());
        List<WorkTask> tasks = workTaskRepository.findUpcomingDue(today.minusDays(7), warningEnd);
        for (WorkTask task : tasks) {
            long daysUntil = java.time.temporal.ChronoUnit.DAYS.between(today, task.getPlannedCompletionDate());
            if (daysUntil <= tencentDocsProperties.getOverdueWarningDays()) {
                createOverdueWarning(task.getAssignee(), task, daysUntil);
            }
        }
    }

    NotificationDto toDto(Notification n) {
        return new NotificationDto(n.getId(), n.getTitle(), n.getMessage(), n.isRead(),
                n.getTask() != null ? n.getTask().getId() : null);
    }
}
