package com.apiforge.service;

import com.apiforge.config.ApiApplicationReadiness;
import com.apiforge.service.ApiKeyRateLimitPolicyOutboxService.ClaimedEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

@Component
public class ApiKeyRateLimitPolicyOutboxDispatcher {

    private static final Logger logger =
            LoggerFactory.getLogger(ApiKeyRateLimitPolicyOutboxDispatcher.class);

    private static final int MAX_EVENTS_PER_RUN = 50;
    private static final int MAX_ATTEMPTS = 8;
    private static final long MAX_BACKOFF_SECONDS = 300;

    private final ApiKeyRateLimitPolicyOutboxService outboxService;
    private final ApiKeyRateLimitPolicyActivationStore activationStore;
    private final ApiApplicationReadiness readiness;

    public ApiKeyRateLimitPolicyOutboxDispatcher(
            ApiKeyRateLimitPolicyOutboxService outboxService,
            ApiKeyRateLimitPolicyActivationStore activationStore,
            ApiApplicationReadiness readiness) {
        this.outboxService = outboxService;
        this.activationStore = activationStore;
        this.readiness = readiness;
    }

    @Scheduled(fixedDelay = 1000, initialDelay = 1000)
    public void dispatchDueEvents() {
        try {
            dispatchBatch();
        } finally {
            refreshReadiness();
        }
    }

    private void dispatchBatch() {
        for (int dispatched = 0; dispatched < MAX_EVENTS_PER_RUN; dispatched++) {
            Optional<ClaimedEvent> claim;
            try {
                claim = outboxService.claimNextDueEvent(Instant.now());
            } catch (OptimisticLockingFailureException exception) {
                continue;
            } catch (DataAccessException exception) {
                logger.warn("Unable to claim policy outbox event ({})",
                        exception.getClass().getSimpleName());
                return;
            }

            if (claim.isEmpty()) {
                return;
            }
            dispatch(claim.get());
        }
    }

    private void refreshReadiness() {
        if (!readiness.isPolicySnapshotReconciliationPrepared()
                || readiness.arePolicySnapshotsReady()) {
            return;
        }
        try {
            if (outboxService.currentSnapshotsArePublished()) {
                readiness.markPolicySnapshotsReady();
            }
        } catch (DataAccessException exception) {
            logger.warn("Unable to verify policy snapshot readiness ({})",
                    exception.getClass().getSimpleName());
        }
    }

    private void dispatch(ClaimedEvent claim) {
        if (claim.attemptCount() > MAX_ATTEMPTS) {
            finishAsFailed(claim, "MAX_ATTEMPTS_EXCEEDED");
            return;
        }

        try {
            if (!activationStore.activate(claim)) {
                finishAsFailed(claim, "SUPERSEDED_EVENT");
                return;
            }
        } catch (ApiKeyRateLimitPolicyActivationException exception) {
            logger.warn(
                    "Policy activation failed for outbox event {} ({})",
                    claim.eventId(),
                    exception.getErrorCode());
            if (exception.isRetryable() && claim.attemptCount() < MAX_ATTEMPTS) {
                scheduleRetry(claim, exception.getErrorCode());
            } else {
                finishAsFailed(claim, exception.getErrorCode());
            }
            return;
        }

        try {
            outboxService.markPublished(claim, Instant.now());
        } catch (DataAccessException exception) {
            logger.warn(
                    "Unable to complete policy outbox event {} ({})",
                    claim.eventId(),
                    exception.getClass().getSimpleName());
        }
    }

    private void scheduleRetry(ClaimedEvent claim, String errorCode) {
        long exponent = Math.min(claim.attemptCount() - 1L, 8L);
        long delaySeconds = Math.min(1L << exponent, MAX_BACKOFF_SECONDS);
        try {
            outboxService.scheduleRetry(
                    claim,
                    Instant.now().plus(Duration.ofSeconds(delaySeconds)),
                    errorCode);
        } catch (DataAccessException exception) {
            logger.warn(
                    "Unable to schedule retry for policy outbox event {} ({})",
                    claim.eventId(),
                    exception.getClass().getSimpleName());
        }
    }

    private void finishAsFailed(ClaimedEvent claim, String errorCode) {
        try {
            outboxService.markFailed(claim, Instant.now(), errorCode);
        } catch (DataAccessException exception) {
            logger.warn(
                    "Unable to fail policy outbox event {} ({})",
                    claim.eventId(),
                    exception.getClass().getSimpleName());
        }
    }
}
