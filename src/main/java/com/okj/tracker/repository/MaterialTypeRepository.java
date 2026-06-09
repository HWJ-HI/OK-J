package com.okj.tracker.repository;

import com.okj.tracker.model.entity.MaterialType;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface MaterialTypeRepository extends JpaRepository<MaterialType, Long> {

    List<MaterialType> findByActiveTrueOrderBySortOrderAscNameAsc();

    Optional<MaterialType> findByName(String name);
}
