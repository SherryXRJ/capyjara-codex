package com.capyjara.common.cache;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("capyjara.cache")
public class CacheProperties {

    private Duration defaultTtl = Duration.ofMinutes(10);
    private int statisticsIntervalMinutes = 0;

    public Duration getDefaultTtl() {
        return defaultTtl;
    }

    public void setDefaultTtl(Duration defaultTtl) {
        this.defaultTtl = defaultTtl;
    }

    public int getStatisticsIntervalMinutes() {
        return statisticsIntervalMinutes;
    }

    public void setStatisticsIntervalMinutes(int statisticsIntervalMinutes) {
        this.statisticsIntervalMinutes = statisticsIntervalMinutes;
    }
}
