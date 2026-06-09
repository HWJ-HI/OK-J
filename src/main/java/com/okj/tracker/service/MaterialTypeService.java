package com.okj.tracker.service;

import com.okj.tracker.dto.MaterialTypeDto;
import com.okj.tracker.dto.MaterialTypeRequest;
import com.okj.tracker.model.entity.MaterialType;
import com.okj.tracker.repository.MaterialTypeRepository;
import com.okj.tracker.repository.WorkTaskRepository;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class MaterialTypeService {

    private final MaterialTypeRepository materialTypeRepository;
    private final WorkTaskRepository workTaskRepository;

    @PostConstruct
    void initDefaults() {
        if (materialTypeRepository.count() == 0) {
            save("开工资料", "开工报告、任务审批等", 1);
            save("竣工资料", "竣工报告、验收资料等", 2);
            save("结算资料", "结算书、审减说明等", 3);
            save("采购资料", "采购流程、到货确认等", 4);
            save("施工任务书", "施工任务书及审单", 5);
        }
    }

    private void save(String name, String desc, int order) {
        MaterialType type = new MaterialType();
        type.setName(name);
        type.setDescription(desc);
        type.setSortOrder(order);
        materialTypeRepository.save(type);
    }

    public List<MaterialTypeDto> listActive() {
        return materialTypeRepository.findByActiveTrueOrderBySortOrderAscNameAsc().stream()
                .map(this::toDto)
                .toList();
    }

    public List<MaterialTypeDto> listAll() {
        return materialTypeRepository.findAll().stream().map(this::toDto).toList();
    }

    @Transactional
    public MaterialTypeDto create(MaterialTypeRequest request) {
        materialTypeRepository.findByName(request.name()).ifPresent(t -> {
            throw new IllegalArgumentException("资料类型已存在: " + request.name());
        });
        MaterialType type = new MaterialType();
        type.setName(request.name());
        type.setDescription(request.description());
        if (request.sortOrder() != null) {
            type.setSortOrder(request.sortOrder());
        }
        return toDto(materialTypeRepository.save(type));
    }

    @Transactional
    public void deactivate(Long id) {
        MaterialType type = materialTypeRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("资料类型不存在"));
        type.setActive(false);
        materialTypeRepository.save(type);
    }

    @Transactional
    public void deletePermanently(Long id) {
        MaterialType type = materialTypeRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("资料类型不存在"));
        if (workTaskRepository.existsByMaterialTypeId(id)) {
            throw new IllegalArgumentException("该资料类型已被工作任务使用，无法删除");
        }
        materialTypeRepository.delete(type);
    }

    public MaterialType getEntity(Long id) {
        return materialTypeRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("资料类型不存在"));
    }

    MaterialTypeDto toDto(MaterialType type) {
        return new MaterialTypeDto(type.getId(), type.getName(), type.getDescription(),
                type.getSortOrder(), type.isActive());
    }
}
