package com.okj.tracker.repository;

import com.okj.tracker.model.entity.OperationLog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface OperationLogRepository extends JpaRepository<OperationLog, Long> {

    @Query("""
            SELECT l FROM OperationLog l
            JOIN FETCH l.operator
            ORDER BY l.createdAt DESC
            """)
    List<OperationLog> findRecent();

    long countByOperatorId(Long operatorId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("DELETE FROM OperationLog l WHERE l.operator.id = :operatorId")
    void deleteByOperatorId(@Param("operatorId") Long operatorId);
}
