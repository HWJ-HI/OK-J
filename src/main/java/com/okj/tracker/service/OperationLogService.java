package com.okj.tracker.service;

import com.okj.tracker.dto.OperationLogDto;
import com.okj.tracker.model.entity.OperationLog;
import com.okj.tracker.model.entity.User;
import com.okj.tracker.model.enums.OperationAction;
import com.okj.tracker.repository.OperationLogRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class OperationLogService {

    private static final Map<OperationAction, String> LABELS = Map.ofEntries(
            Map.entry(OperationAction.ASSIGN, "派发任务"),
            Map.entry(OperationAction.COMPLETE, "标记完成"),
            Map.entry(OperationAction.REVERT, "打回任务"),
            Map.entry(OperationAction.DELETE, "删除任务"),
            Map.entry(OperationAction.SYNC_PROJECT, "导入项目"),
            Map.entry(OperationAction.SYNC_DOCS, "同步文档"),
            Map.entry(OperationAction.CONFIG_UPDATE, "更新配置"),
            Map.entry(OperationAction.USER_CREATE, "创建账号"),
            Map.entry(OperationAction.USER_DEACTIVATE, "停用账号"),
            Map.entry(OperationAction.USER_DELETE, "删除账号"),
            Map.entry(OperationAction.USER_PASSWORD_RESET, "重置密码")
    );

    private final OperationLogRepository repository;

    @Transactional
    public void log(User operator, OperationAction action, String targetType, Long targetId, String detail) {
        OperationLog log = new OperationLog();
        log.setOperator(operator);
        log.setAction(action);
        log.setTargetType(targetType);
        log.setTargetId(targetId);
        log.setDetail(detail);
        repository.save(log);
    }

    public List<OperationLogDto> listRecent(int limit) {
        return repository.findRecent().stream()
                .limit(Math.max(limit, 1))
                .map(this::toDto)
                .toList();
    }

    private OperationLogDto toDto(OperationLog log) {
        return new OperationLogDto(
                log.getId(),
                log.getOperator().getDisplayName(),
                log.getAction(),
                LABELS.getOrDefault(log.getAction(), log.getAction().name()),
                log.getTargetType(),
                log.getTargetId(),
                log.getDetail(),
                log.getCreatedAt()
        );
    }
}
