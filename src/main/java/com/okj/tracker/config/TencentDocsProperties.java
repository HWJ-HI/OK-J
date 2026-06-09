package com.okj.tracker.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Getter
@Setter
@Configuration
@ConfigurationProperties(prefix = "tencent-docs")
public class TencentDocsProperties {

    private String mcpBaseUrl = "https://docs.qq.com/openapi/mcp";
    private String openapiBaseUrl = "https://docs.qq.com/openapi/smartbook/v2";
    private String token = "";
    private String accessToken = "";
    private String clientId = "";
    private String openId = "";
    private String fileId = "";
    private String workPlanSheetId = "";
    private String projectSheetId = "";
    private String syncCron = "0 */30 * * * *";
    private int overdueWarningDays = 3;

    public boolean isMcpConfigured() {
        return token != null && !token.isBlank();
    }

    public boolean isOpenApiConfigured() {
        return accessToken != null && !accessToken.isBlank()
                && clientId != null && !clientId.isBlank()
                && openId != null && !openId.isBlank();
    }

    public boolean isSyncConfigured() {
        return fileId != null && !fileId.isBlank()
                && (isMcpConfigured() || isOpenApiConfigured());
    }
}
