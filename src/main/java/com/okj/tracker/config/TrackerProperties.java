package com.okj.tracker.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Getter
@Setter
@Configuration
@ConfigurationProperties(prefix = "tracker")
public class TrackerProperties {

    private String defaultAdminUsername = "admin";
    private String defaultAdminPassword = "admin123";
}
