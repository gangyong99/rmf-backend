package com.rmfbackend.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Getter
@Setter
@ConfigurationProperties(prefix = "rmf.api")
public class OpenRmfProperties {
    private String baseUrl = "http://localhost:8000";
    private String token = "";
    private int connectTimeoutMs = 2000;
    private int responseTimeoutMs = 5000;
    private int totalTimeoutMs = 10000;
    private int maxInMemoryBytes = 16 * 1024 * 1024;
}
