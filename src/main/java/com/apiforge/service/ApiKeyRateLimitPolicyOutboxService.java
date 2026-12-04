package com.apiforge.service;

import com.apiforge.entity.ApiKeyRateLimitPolicyPublicationEvent;
import com.apiforge.entity.ApiKeyRateLimitPolicyPublicationEvent.Status;
import com.apiforge.repository.ApiKeyRateLimitPolicyPublicationEventRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
public class ApiKeyRateLimitPolicyOutboxService {

    private static final long CLAIM_LEASE_SECONDS = 30;

    private final ApiKeyRateLimitPolicyPublicationEventRepository eventRepository;

    public ApiKeyRateLimitPolicyOutboxService(
            ApiKeyRateLimitPolicyPublicationEventRepository eventRepository) {
        this.eventRepository = eventRepository;
    }

    @Transactional
    public Optional<ClaimedEvent> claimNextDueEvent(Instant now) {
        List<ApiKeyRateLimitPolicyPublicationEvent> dueEvents =
                eventRepository.findDuePending(
                        Status.PENDING, now, PageRequest.of(0, 1));
        List<ApiKeyRateLimitPolicyPublicationEvent> expiredClaims =
                eventRepository.findExpiredClaims(
                        Status.PROCESSING, now, PageRequest.of(0, 1));
        if (dueEvents.isEmpty() && expiredClaims.isEmpty()) {
            return Optional.empty();
        }

        ApiKeyRateLimitPolicyPublicationEvent event;
        if (dueEvents.isEmpty()) {
            event = expiredClaims.get(0);
        } else if (expiredClaims.isEmpty()) {
            event = dueEvents.get(0);
        } else {
            ApiKeyRateLimitPolicyPublicationEvent pending = dueEvents.get(0);
            ApiKeyRateLimitPolicyPublicationEvent expired = expiredClaims.get(0);
            Instant pendingDueAt = pending.getNextAttemptAt();
            Instant expiredAt = expired.getLeaseUntil();
            int dueTimeOrder = pendingDueAt.compareTo(expiredAt);
            event = dueTimeOrder < 0
                    || (dueTimeOrder == 0
                            && pending.getEventId() < expired.getEventId())
                    ? pending
                    : expired;
        }
        String claimToken = UUID.randomUUID().toString();
        event.claim(claimToken, now, now.plusSeconds(CLAIM_LEASE_SECONDS));
        eventRepository.saveAndFlush(event);
        return Optional.of(new ClaimedEvent(
                event.getEventId(),
                event.getAggregateType(),
                event.getAggregateId(),
                event.getPolicyVersion(),
                event.getSnapshotPayload(),
                event.getPayloadHash(),
                event.hasValidPayloadHash(),
                event.getAttemptCount(),
                claimToken));
    }

    @Transactional(readOnly = true)
    public boolean currentSnapshotsArePublished() {
        return eventRepository.countUnpublishedCurrentSnapshots() == 0;
    }

    @Transactional
    public boolean markPublished(ClaimedEvent claim, Instant publishedAt) {
        ApiKeyRateLimitPolicyPublicationEvent event = findEvent(claim.eventId());
        if (!event.markPublished(claim.claimToken(), publishedAt)) {
            return false;
        }
        eventRepository.saveAndFlush(event);
        return true;
    }

    @Transactional
    public boolean scheduleRetry(
            ClaimedEvent claim, Instant nextAttemptAt, String errorCode) {
        ApiKeyRateLimitPolicyPublicationEvent event = findEvent(claim.eventId());
        if (!event.scheduleRetry(claim.claimToken(), nextAttemptAt, errorCode)) {
            return false;
        }
        eventRepository.saveAndFlush(event);
        return true;
    }

    @Transactional
    public boolean markFailed(ClaimedEvent claim, Instant failedAt, String errorCode) {
        ApiKeyRateLimitPolicyPublicationEvent event = findEvent(claim.eventId());
        if (!event.markFailed(claim.claimToken(), failedAt, errorCode)) {
            return false;
        }
        eventRepository.saveAndFlush(event);
        return true;
    }

    private ApiKeyRateLimitPolicyPublicationEvent findEvent(Long eventId) {
        return eventRepository.findById(eventId)
                .orElseThrow(() -> new IllegalStateException(
                        "A claimed policy publication event no longer exists"));
    }

    public record ClaimedEvent(
            Long eventId,
            String aggregateType,
            Long aggregateId,
            long policyVersion,
            String snapshotPayload,
            String payloadHash,
            boolean payloadHashValid,
            int attemptCount,
            String claimToken) {

        public boolean hasValidPayloadHash() {
            return payloadHashValid;
        }
    }
}
