package com.okj.tracker.service;

import com.okj.tracker.config.TencentDocsProperties;
import com.okj.tracker.dto.ProjectDto;
import com.okj.tracker.dto.ProjectSyncResult;
import com.okj.tracker.model.entity.Project;
import com.okj.tracker.model.entity.ProjectType;
import com.okj.tracker.repository.ProjectRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
public class ProjectService {

    private final ProjectRepository projectRepository;
    private final ProjectTypeService projectTypeService;

    public List<ProjectDto> listAll() {
        return projectRepository.findAllWithTypeOrderByTypeAndName().stream()
                .map(this::toDto).toList();
    }

    public List<ProjectDto> listByType(Long projectTypeId) {
        return projectRepository.findByProjectTypeIdOrderByNameAsc(projectTypeId).stream()
                .map(this::toDto).toList();
    }

    public List<ProjectDto> searchByTypeAndKeyword(Long projectTypeId, String keyword) {
        return projectRepository
                .findByProjectTypeIdAndNameContainingIgnoreCaseOrderByNameAsc(projectTypeId, keyword)
                .stream().map(this::toDto).toList();
    }

    public Project getEntity(Long id) {
        return projectRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("项目不存在"));
    }

    @Transactional
    public ProjectSyncResult importNewFromSheet(ProjectType type, List<String> namesFromSheet) {
        List<String> addedNames = new ArrayList<>();
        int row = type.getStartRow();
        for (String raw : namesFromSheet) {
            String name = raw == null ? "" : raw.trim();
            if (name.isEmpty()) {
                row++;
                continue;
            }
            if (!projectRepository.existsByProjectTypeIdAndName(type.getId(), name)) {
                Project project = new Project();
                project.setProjectType(type);
                project.setName(name);
                project.setSourceRow(row);
                project.setTencentSheetId(type.getSheetId());
                project.setSyncedAt(Instant.now());
                projectRepository.save(project);
                addedNames.add(name);
            }
            row++;
        }
        int existing = projectRepository.findByProjectTypeIdOrderByNameAsc(type.getId()).size();
        String message = addedNames.isEmpty()
                ? "未发现新增项目，当前共 " + existing + " 个项目"
                : "成功新增 " + addedNames.size() + " 个项目，当前共 " + existing + " 个";
        return new ProjectSyncResult(addedNames.size(), namesFromSheet.size(),
                existing, addedNames, message);
    }

    @Transactional
    public Project upsertFromTencent(String name, String region, String manager, String remark,
                                     String recordId, String sheetId) {
        Project project = projectRepository.findByTencentRecordId(recordId)
                .orElseGet(() -> projectRepository.findByName(name).orElse(new Project()));
        project.setName(name);
        project.setRegion(region);
        project.setManagerName(manager);
        project.setRemark(remark);
        project.setTencentRecordId(recordId);
        project.setTencentSheetId(sheetId);
        project.setSyncedAt(Instant.now());
        return projectRepository.save(project);
    }

    ProjectDto toDto(Project project) {
        Long typeId = project.getProjectType() != null ? project.getProjectType().getId() : null;
        String typeName = project.getProjectType() != null ? project.getProjectType().getName() : null;
        return new ProjectDto(
                project.getId(), typeId, typeName, project.getName(),
                project.getRegion(), project.getManagerName(), project.getRemark(),
                project.getSourceRow()
        );
    }
}
