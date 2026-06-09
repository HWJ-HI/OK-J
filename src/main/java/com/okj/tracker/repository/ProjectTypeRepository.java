package com.okj.tracker.repository;

import com.okj.tracker.model.entity.ProjectType;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ProjectTypeRepository extends JpaRepository<ProjectType, Long> {

    List<ProjectType> findByActiveTrueOrderBySortOrderAscNameAsc();

    List<ProjectType> findAllByOrderBySortOrderAscNameAsc();

    Optional<ProjectType> findByName(String name);
}
