package com.apiforge.config;

import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.HealthIndicator;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

@Component
public class ApiApplicationReadiness implements HealthIndicator {

    private volatile boolean ready;

    @EventListener(ApplicationReadyEvent.class)
    public void markReady() {
        ready = true;
    }

    public boolean isReady() {
        return ready;
    }

    @Override
    public Health health() {
        return ready ? Health.up().build() : Health.down().build();
    }
}
