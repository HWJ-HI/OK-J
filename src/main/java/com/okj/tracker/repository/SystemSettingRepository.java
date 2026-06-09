package com.okj.tracker.repository;

import com.okj.tracker.model.entity.SystemSetting;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface SystemSettingRepository extends JpaRepository<SystemSetting, Long> {

    Optional<SystemSetting> findByConfigKey(String configKey);
}
