package com.okj.tracker.model.entity;

import com.okj.tracker.model.enums.TaskStatus;
import com.okj.tracker.model.enums.TimelinessStatus;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.time.LocalDate;

@Entity
@Table(name = "work_tasks", indexes = {
        @Index(name = "idx_task_assignee", columnList = "assigneeId"),
        @Index(name = "idx_task_planned_date", columnList = "plannedCompletionDate")
})
@Getter
@Setter
@NoArgsConstructor
public class WorkTask {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "project_id", nullable = false)
    private Project project;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "material_type_id", nullable = false)
    private MaterialType materialType;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "assigner_id", nullable = false)
    private User assigner;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "assignee_id", nullable = false)
    private User assignee;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private TaskStatus status = TaskStatus.NOT_STARTED;

    @Column(length = 512)
    private String stagnationReason;

    @Column(length = 512)
    private String revertReason;

    private LocalDate assignedDate;

    private LocalDate plannedCompletionDate;

    private LocalDate actualCompletionDate;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private TimelinessStatus timelinessStatus = TimelinessStatus.PENDING;

    /** 偏差天数：正=提前，负=逾期 */
    private Integer deviationDays;

    @Column(length = 64)
    private String tencentRecordId;

    @Column(nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    private Instant updatedAt = Instant.now();

    @PreUpdate
    void onUpdate() {
        updatedAt = Instant.now();
    }
}
