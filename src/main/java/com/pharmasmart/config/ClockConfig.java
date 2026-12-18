package com.pharmasmart.config;

import java.time.Clock;
import java.time.ZoneId;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Business time. Dates such as "today's sales" and expiry buckets are computed in the
 * pharmacy's time zone (default Asia/Kolkata), not the server's. Injecting a Clock also
 * keeps date-dependent logic testable.
 */
@Configuration
public class ClockConfig {

    @Bean
    public Clock businessClock(@Value("${pharmasmart.timezone:Asia/Kolkata}") String zoneId) {
        return Clock.system(ZoneId.of(zoneId));
    }
}
