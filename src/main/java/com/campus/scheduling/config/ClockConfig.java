package com.campus.scheduling.config;

import java.time.Clock;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.campus.scheduling.engine.daa.model.SchedulingProperties;

/**
 * Supplies the campus-local {@link Clock}. Booking dates and times are campus wall-clock values,
 * so "now" must use the same zone ({@code app.scheduling.time-zone}).
 */
@Configuration
public class ClockConfig {

    @Bean
    public Clock campusClock(SchedulingProperties properties) {
        return Clock.system(properties.zoneId());
    }
}