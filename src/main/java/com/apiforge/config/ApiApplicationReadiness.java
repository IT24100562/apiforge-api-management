package com.apiforge.config;

import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.HealthIndicator;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

@Component
public class ApiApplicationReadiness implements HealthIndicator {

    private volatile boolean applicationStarted;
    private volatile boolean reconciliationPrepared;
    private volatile boolean policySnapshotsReady;

    @EventListener(ApplicationReadyEvent.class)
    public void markReady() {
        applicationStarted = true;
    }

    public boolean isReady() {
        return applicationStarted && policySnapshotsReady;
    }

    public void beginPolicySnapshotReconciliation() {
        reconciliationPrepared = false;
        policySnapshotsReady = false;
    }

    public void markPolicySnapshotReconciliationPrepared() {
        reconciliationPrepared = true;
    }

    public boolean isPolicySnapshotReconciliationPrepared() {
        return reconciliationPrepared;
    }

    public boolean arePolicySnapshotsReady() {
        return policySnapshotsReady;
    }

    public void markPolicySnapshotsReady() {
        if (reconciliationPrepared) {
            policySnapshotsReady = true;
        }
    }

    @Override
    public Health health() {
        return isReady() ? Health.up().build() : Health.down().build();
    }
}
