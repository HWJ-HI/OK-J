package com.okj.tracker.service;

import com.okj.tracker.config.TencentDocsProperties;
import com.okj.tracker.dto.DrainageCloudLinkDto;
import com.okj.tracker.dto.DrainageCloudLinkRequest;
import com.okj.tracker.dto.TencentDocsConfigDto;
import com.okj.tracker.dto.TencentDocsConfigRequest;
import com.okj.tracker.model.entity.SystemSetting;
import com.okj.tracker.repository.SystemSettingRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class SystemSettingService {

    public static final String KEY_TOKEN = "tencent.token";
    public static final String KEY_FILE_ID = "tencent.fileId";
    public static final String KEY_WORK_PLAN_SHEET = "tencent.workPlanSheetId";
    public static final String KEY_DRAINAGE_CLOUD_URL = "link.drainageCloud.url";

    private final SystemSettingRepository repository;
    private final TencentDocsProperties properties;

    public String getEffectiveToken() {
        return firstNonBlank(getValue(KEY_TOKEN), properties.getToken());
    }

    public String getEffectiveFileId() {
        return firstNonBlank(getValue(KEY_FILE_ID), properties.getFileId());
    }

    public String getEffectiveWorkPlanSheetId() {
        return firstNonBlank(getValue(KEY_WORK_PLAN_SHEET), properties.getWorkPlanSheetId());
    }

    public boolean isMcpConfigured() {
        String token = getEffectiveToken();
        return token != null && !token.isBlank();
    }

    public boolean isSyncConfigured() {
        String fileId = getEffectiveFileId();
        return fileId != null && !fileId.isBlank() && isMcpConfigured();
    }

    public TencentDocsConfigDto getTencentDocsConfig() {
        String token = getValue(KEY_TOKEN);
        boolean configured = token != null && !token.isBlank();
        String masked = configured ? maskToken(token) : "";
        return new TencentDocsConfigDto(
                masked,
                configured || (properties.getToken() != null && !properties.getToken().isBlank()),
                firstNonBlank(getValue(KEY_FILE_ID), properties.getFileId()),
                firstNonBlank(getValue(KEY_WORK_PLAN_SHEET), properties.getWorkPlanSheetId())
        );
    }

    @Transactional
    public TencentDocsConfigDto updateTencentDocsConfig(TencentDocsConfigRequest request) {
        if (request.token() != null && !request.token().isBlank()) {
            setValue(KEY_TOKEN, request.token().trim());
        }
        if (request.fileId() != null) {
            setValue(KEY_FILE_ID, request.fileId().trim());
        }
        if (request.workPlanSheetId() != null) {
            setValue(KEY_WORK_PLAN_SHEET, request.workPlanSheetId().trim());
        }
        return getTencentDocsConfig();
    }

    public DrainageCloudLinkDto getDrainageCloudLink() {
        String url = normalizeUrl(getValue(KEY_DRAINAGE_CLOUD_URL));
        return new DrainageCloudLinkDto(url, !url.isBlank());
    }

    @Transactional
    public DrainageCloudLinkDto updateDrainageCloudLink(DrainageCloudLinkRequest request) {
        String url = request.url() == null ? "" : normalizeUrl(request.url());
        if (!url.isBlank() && !isValidHttpUrl(url)) {
            throw new IllegalArgumentException("请输入有效的 http 或 https 链接");
        }
        setValue(KEY_DRAINAGE_CLOUD_URL, url);
        return getDrainageCloudLink();
    }

    private static String normalizeUrl(String url) {
        return url == null ? "" : url.trim();
    }

    private static boolean isValidHttpUrl(String url) {
        return url.startsWith("http://") || url.startsWith("https://");
    }

    private String getValue(String key) {
        return repository.findByConfigKey(key).map(SystemSetting::getConfigValue).orElse(null);
    }

    private void setValue(String key, String value) {
        SystemSetting setting = repository.findByConfigKey(key).orElseGet(() -> {
            SystemSetting s = new SystemSetting();
            s.setConfigKey(key);
            return s;
        });
        setting.setConfigValue(value == null ? "" : value);
        repository.save(setting);
    }

    private static String firstNonBlank(String a, String b) {
        if (a != null && !a.isBlank()) {
            return a.trim();
        }
        if (b != null && !b.isBlank()) {
            return b.trim();
        }
        return "";
    }

    static String maskToken(String token) {
        if (token == null || token.length() <= 8) {
            return "****";
        }
        return token.substring(0, 4) + "****" + token.substring(token.length() - 4);
    }
}
