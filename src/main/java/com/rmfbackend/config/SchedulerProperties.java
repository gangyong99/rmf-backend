package com.rmfbackend.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Getter
@Setter
@ConfigurationProperties(prefix = "rmf.poll")
public class SchedulerProperties {
    private long mirrorIntervalMs = 7000L;
    private long activeIntervalMs = 1500L;
    private int mirrorPageSize = 500;
    private boolean shedlockEnabled = false;
}
