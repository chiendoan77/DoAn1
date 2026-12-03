package com.doan1.profile.service;

import com.doan1.profile.entity.ProfileOutboxEvent;
import com.doan1.profile.event.ProviderDecisionEvent;
import com.doan1.profile.repository.ProfileOutboxEventRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;

import java.util.UUID;

@Service
public class ProviderCategoryEventOutbox {
    private final ProfileOutboxEventRepository events;
    private final ObjectMapper objectMapper;

    public ProviderCategoryEventOutbox(ProfileOutboxEventRepository events, ObjectMapper objectMapper) {
        this.events = events;
        this.objectMapper = objectMapper;
    }

    public UUID enqueue(
            String eventType, UUID providerId, UUID accountId, String categoryId, String reason) {
        UUID eventId = UUID.randomUUID();
        ProviderDecisionEvent event = new ProviderDecisionEvent(
                eventId, eventType, providerId, accountId, reason, categoryId);
        try {
            String routingKey = "profile.provider.category."
                    + ("ProviderCategoryApproved".equals(eventType) ? "approved" : "rejected");
            events.save(new ProfileOutboxEvent(
                    eventId, eventType, objectMapper.writeValueAsString(event), "doan1.events", routingKey));
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Could not serialize the provider category event.", exception);
        }
        return eventId;
    }
}
