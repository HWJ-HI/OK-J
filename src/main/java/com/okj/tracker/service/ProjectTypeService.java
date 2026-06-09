package com.okj.tracker.service;

import com.okj.tracker.dto.ProjectTypeDto;
import com.okj.tracker.dto.ProjectTypeRequest;
import com.okj.tracker.model.entity.ProjectType;
import com.okj.tracker.repository.ProjectTypeRepository;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class ProjectTypeService {

    private final ProjectTypeRepository projectTypeRepository;

    @PostConstruct
    void initDefaults() {
        if (projectTypeRepository.count() == 0) {
            saveType("电气", "", 1);
            saveType("水泵", "", 2);
            saveType("机械", "", 3);
        }
    }

    private void saveType(String name, String sheetId, int order) {
        ProjectType type = new ProjectType();
        type.setName(name);
        type.setSheetId(sheetId);
        type.setSortOrder(order);
        projectTypeRepository.save(type);
    }

    public List<ProjectTypeDto> listActive() {
        return projectTypeRepository.findByActiveTrueOrderBySortOrderAscNameAsc().stream()
                .map(this::toDto).toList();
    }

    public List<ProjectTypeDto> listAll() {
        return projectTypeRepository.findAllByOrderBySortOrderAscNameAsc().stream()
                .map(this::toDto).toList();
    }

    @Transactional
    public ProjectTypeDto create(ProjectTypeRequest request) {
        projectTypeRepository.findByName(request.name()).ifPresent(t -> {
            throw new IllegalArgumentException("项目类型已存在: " + request.name());
        });
        return toDto(projectTypeRepository.save(fromRequest(new ProjectType(), request)));
    }

    @Transactional
    public ProjectTypeDto update(Long id, ProjectTypeRequest request) {
        ProjectType type = getEntity(id);
        if (!type.getName().equals(request.name())) {
            projectTypeRepository.findByName(request.name()).ifPresent(t -> {
                throw new IllegalArgumentException("项目类型已存在: " + request.name());
            });
        }
        return toDto(projectTypeRepository.save(fromRequest(type, request)));
    }

    @Transactional
    public void deactivate(Long id) {
        ProjectType type = getEntity(id);
        type.setActive(false);
        projectTypeRepository.save(type);
    }

    public ProjectType getEntity(Long id) {
        return projectTypeRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("项目类型不存在"));
    }

    private ProjectType fromRequest(ProjectType type, ProjectTypeRequest request) {
        type.setName(request.name());
        type.setFileId(blankToNull(request.fileId()));
        type.setSheetId(request.sheetId());
        if (request.nameColumn() != null && !request.nameColumn().isBlank()) {
            type.setNameColumn(request.nameColumn().trim().toUpperCase());
        }
        if (request.startRow() != null) {
            type.setStartRow(request.startRow());
        }
        if (request.maxRows() != null) {
            type.setMaxRows(request.maxRows());
        }
        if (request.sortOrder() != null) {
            type.setSortOrder(request.sortOrder());
        }
        return type;
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    ProjectTypeDto toDto(ProjectType type) {
        return new ProjectTypeDto(
                type.getId(), type.getName(), type.getFileId(), type.getSheetId(),
                type.getNameColumn(), type.getStartRow(), type.getMaxRows(),
                type.getSortOrder(), type.isActive()
        );
    }
}
