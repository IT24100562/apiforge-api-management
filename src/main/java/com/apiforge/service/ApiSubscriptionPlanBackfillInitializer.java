package com.apiforge.service;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class ApiSubscriptionPlanBackfillInitializer implements ApplicationRunner {

    private final ApiSubscriptionPlanBackfillService backfillService;

    public ApiSubscriptionPlanBackfillInitializer(
            ApiSubscriptionPlanBackfillService backfillService) {
        this.backfillService = backfillService;
    }

    @Override
    public void run(ApplicationArguments arguments) {
        while (backfillService.backfillNextBatch() > 0) {
            // Each batch commits independently to bound lock duration and transaction size.
        }
    }
}
