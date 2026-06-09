package com.okj.tracker.repository;

import com.okj.tracker.model.entity.WorkTask;
import com.okj.tracker.model.enums.TaskStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface WorkTaskRepository extends JpaRepository<WorkTask, Long> {

    Optional<WorkTask> findByTencentRecordId(String tencentRecordId);

    @Query("""
            SELECT t FROM WorkTask t
            JOIN FETCH t.project p
            LEFT JOIN FETCH p.projectType
            JOIN FETCH t.materialType
            JOIN FETCH t.assigner
            JOIN FETCH t.assignee
            WHERE t.assignee.id = :assigneeId
              AND t.status <> com.okj.tracker.model.enums.TaskStatus.COMPLETED
            ORDER BY t.plannedCompletionDate ASC NULLS LAST, t.createdAt DESC
            """)
    List<WorkTask> findPendingByAssignee(@Param("assigneeId") Long assigneeId);

    @Query("""
            SELECT t FROM WorkTask t
            JOIN FETCH t.project p
            LEFT JOIN FETCH p.projectType
            JOIN FETCH t.materialType
            JOIN FETCH t.assigner
            JOIN FETCH t.assignee
            WHERE t.assignee.id = :assigneeId
              AND t.status = com.okj.tracker.model.enums.TaskStatus.COMPLETED
              AND t.actualCompletionDate = :date
            ORDER BY t.updatedAt DESC
            """)
    List<WorkTask> findCompletedOnDate(@Param("assigneeId") Long assigneeId,
                                       @Param("date") LocalDate date);

    @Query("""
            SELECT t FROM WorkTask t
            JOIN FETCH t.project
            JOIN FETCH t.materialType
            JOIN FETCH t.assignee
            WHERE t.status <> com.okj.tracker.model.enums.TaskStatus.COMPLETED
              AND t.plannedCompletionDate IS NOT NULL
              AND t.plannedCompletionDate BETWEEN :from AND :to
            """)
    List<WorkTask> findUpcomingDue(@Param("from") LocalDate from, @Param("to") LocalDate to);

    List<WorkTask> findByStatusNot(TaskStatus status);

    @Query("""
            SELECT t FROM WorkTask t
            JOIN FETCH t.project p
            LEFT JOIN FETCH p.projectType pt
            JOIN FETCH t.materialType
            JOIN FETCH t.assigner
            JOIN FETCH t.assignee
            ORDER BY pt.sortOrder ASC NULLS LAST, pt.name ASC NULLS LAST,
                     p.name ASC, t.plannedCompletionDate ASC NULLS LAST
            """)
    List<WorkTask> findAllForOverview();

    @Query("""
            SELECT t FROM WorkTask t
            JOIN FETCH t.project p
            LEFT JOIN FETCH p.projectType pt
            JOIN FETCH t.materialType
            JOIN FETCH t.assigner
            JOIN FETCH t.assignee
            WHERE t.assigner.id = :assignerId
            ORDER BY t.plannedCompletionDate ASC NULLS LAST, t.createdAt DESC
            """)
    List<WorkTask> findByAssigner(@Param("assignerId") Long assignerId);

    boolean existsByMaterialTypeId(Long materialTypeId);

    @Query("SELECT COUNT(t) > 0 FROM WorkTask t WHERE t.assigner.id = :userId OR t.assignee.id = :userId")
    boolean existsByUserInvolved(@Param("userId") Long userId);

    @Query("SELECT t.id FROM WorkTask t WHERE t.assigner.id = :userId OR t.assignee.id = :userId")
    List<Long> findTaskIdsByUserInvolved(@Param("userId") Long userId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("DELETE FROM WorkTask t WHERE t.assigner.id = :userId OR t.assignee.id = :userId")
    void deleteByUserInvolved(@Param("userId") Long userId);
}
