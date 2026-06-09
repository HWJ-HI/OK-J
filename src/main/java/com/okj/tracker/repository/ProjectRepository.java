package com.okj.tracker.repository;

import com.okj.tracker.model.entity.Project;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ProjectRepository extends JpaRepository<Project, Long> {

    Optional<Project> findByTencentRecordId(String tencentRecordId);

    Optional<Project> findByName(String name);

    Optional<Project> findByProjectTypeIdAndName(Long projectTypeId, String name);

    @Query("""
            SELECT p FROM Project p
            LEFT JOIN FETCH p.projectType
            WHERE p.projectType.id = :projectTypeId
            ORDER BY p.name ASC
            """)
    List<Project> findByProjectTypeIdOrderByNameAsc(@Param("projectTypeId") Long projectTypeId);

    @Query("""
            SELECT p FROM Project p
            LEFT JOIN FETCH p.projectType pt
            WHERE p.projectType.id = :projectTypeId
              AND LOWER(p.name) LIKE LOWER(CONCAT('%', :keyword, '%'))
            ORDER BY p.name ASC
            """)
    List<Project> findByProjectTypeIdAndNameContainingIgnoreCaseOrderByNameAsc(
            @Param("projectTypeId") Long projectTypeId, @Param("keyword") String keyword);

    @Query("""
            SELECT p FROM Project p
            LEFT JOIN FETCH p.projectType
            ORDER BY p.projectType.sortOrder ASC, p.name ASC
            """)
    List<Project> findAllWithTypeOrderByTypeAndName();

    boolean existsByProjectTypeIdAndName(Long projectTypeId, String name);
}
