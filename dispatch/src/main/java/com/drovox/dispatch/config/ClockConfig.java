package com.drovox.dispatch.config;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.ZoneId;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * The task says: treat "now" as fixed (2026-12-15T09:30:00+03:00) and never use the machine clock.
 * Every class that needs the current time asks for this Clock bean instead of calling Instant.now().
 */
@Configuration
public class ClockConfig {

    public static final ZoneId RIYADH = ZoneId.of("Asia/Riyadh");

    @Bean
    public Clock clock(@Value("${app.now}") String now) {
        return Clock.fixed(OffsetDateTime.parse(now).toInstant(), RIYADH);
    }
}
