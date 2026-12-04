package com.apiforge.service;

import com.apiforge.config.ApiApplicationReadiness;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

@Component
@Order(Ordered.LOWEST_PRECEDENCE)
public class ApiKeyRateLimitPolicyInitializer implements ApplicationRunner {

    private final ApiKeyRateLimitPolicyStartupReconciliationService reconciliationService;
    private final ApiApplicationReadiness readiness;

    public ApiKeyRateLimitPolicyInitializer(
            ApiKeyRateLimitPolicyStartupReconciliationService reconciliationService,
            ApiApplicationReadiness readiness) {
        this.reconciliationService = reconciliationService;
        this.readiness = readiness;
    }

    @Override
    public void run(ApplicationArguments arguments) {
        readiness.beginPolicySnapshotReconciliation();
        reconciliationService.prepare();
        readiness.markPolicySnapshotReconciliationPrepared();
    }
}
