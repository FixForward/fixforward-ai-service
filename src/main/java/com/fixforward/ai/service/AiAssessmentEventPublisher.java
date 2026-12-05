package com.fixforward.ai.service;

import com.fixforward.ai.service.AiEventOutboxClaimService.ClaimedOutboxEvent;

/**
 * Publishes a claimed assessment event to the configured message broker.
 */
public interface AiAssessmentEventPublisher {

    void publish(ClaimedOutboxEvent event);
}