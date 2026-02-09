package com.graduation.apialerting.notification;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.stereotype.Service;

/**
 * Service responsible for managing the Dead Letter Queue (DLQ) for failed notifications.
 *
 * Handles recording failed deliveries, retrying failed notifications,
 * and resolving DLQ entries on successful delivery.
 */
@Service
public class NotificationDlqHandler {

    private final NotificationDlqRepository dlqRepository;
    private final NotificationChannelSender channelSender;
    private final NotificationChannelRepository channelRepository;
    private final NotificationTemplateRenderer templateRenderer;
    private final ObjectMapper objectMapper;

    public NotificationDlqHandler(
        NotificationDlqRepository dlqRepository,
        NotificationChannelSender channelSender,
        NotificationChannelRepository channelRepository,
        NotificationTemplateRenderer templateRenderer,
        ObjectMapper objectMapper
    ) {
        this.dlqRepository = dlqRepository;
        this.channelSender = channelSender;
        this.channelRepository = channelRepository;
        this.templateRenderer = templateRenderer;
        this.objectMapper = objectMapper;
    }

    /**
     * Records a new DLQ entry for a failed notification delivery.
     *
     * Creates and persists a DLQ entry containing the message and channel information
     * so the notification can be retried later.
     *
     * @param channel the notification channel
     * @param message the rendered notification message
     * @param payload the payload that failed to be delivered
     * @param reason the failure reason
     */
    public void recordDlq(
        NotificationChannelEntity channel,
        NotificationTemplateRenderer.NotificationMessage message,
        Object payload,
        String reason
    ) {
        NotificationDlqEntity entry = new NotificationDlqEntity();
        entry.setEventType(message.eventType());
        entry.setTemplateType(message.templateType());
        entry.setChannelId(channel.getId());
        entry.setChannelName(channel.getName());
        entry.setFormat(message.format());
        entry.setTitle(trimToMax(message.title(), 512));
        entry.setBody(trimToMax(message.body(), 12000));
        entry.setPayload(toPayloadJson(payload));
        entry.setFailureReason(trimToMax(reason, 2048));
        entry.setRetryCount(0);
        entry.setLastAttemptAt(Instant.now());
        entry.setResolved(false);
        entry.setResolvedAt(null);
        dlqRepository.save(entry);
    }

    /**
     * Updates a DLQ entry after a failed retry attempt.
     *
     * Increments the retry count, records the new failure reason,
     * and updates the last attempt timestamp.
     *
     * @param entry the DLQ entry to update
     * @param reason the new failure reason
     */
    public void updateDlqFailure(NotificationDlqEntity entry, String reason) {
        entry.setFailureReason(trimToMax(reason, 2048));
        entry.setRetryCount(entry.getRetryCount() + 1);
        entry.setLastAttemptAt(Instant.now());
        entry.setResolved(false);
        entry.setResolvedAt(null);
        dlqRepository.save(entry);
    }

    /**
     * Resolves a DLQ entry after successful delivery.
     *
     * Marks the entry as resolved, clears the failure reason,
     * and records the resolution timestamp.
     *
     * @param entry the DLQ entry to resolve (may be null)
     */
    public void resolveDlqOnSuccess(NotificationDlqEntity entry) {
        if (entry == null) {
            return;
        }
        entry.setResolved(true);
        entry.setResolvedAt(Instant.now());
        entry.setFailureReason(null);
        entry.setLastAttemptAt(Instant.now());
        dlqRepository.save(entry);
    }

    /**
     * Retries sending a notification from a DLQ entry.
     *
     * Retrieves the channel and message details from the DLQ entry,
     * attempts to resend the notification, and updates the entry status.
     *
     * @param dlqEntry the DLQ entry to retry
     * @return true if retry succeeded, false otherwise
     */
    public boolean retryDlq(NotificationDlqEntity dlqEntry) {
        if (dlqEntry == null || dlqEntry.getId() == null) {
            return false;
        }

        Long channelId = dlqEntry.getChannelId();
        if (channelId == null) {
            updateDlqFailure(dlqEntry, "Channel ID is missing");
            return false;
        }

        NotificationChannelEntity channel = channelRepository.findById(channelId).orElse(null);
        if (channel == null) {
            updateDlqFailure(dlqEntry, "Channel not found: " + channelId);
            return false;
        }

        if (!channel.isEnabled()) {
            updateDlqFailure(dlqEntry, "Channel is disabled");
            return false;
        }

        // Reconstruct the message from DLQ entry
        NotificationTemplateRenderer.NotificationMessage message =
            new NotificationTemplateRenderer.NotificationMessage(
                dlqEntry.getEventType(),
                dlqEntry.getTemplateType(),
                dlqEntry.getFormat(),
                dlqEntry.getTitle(),
                dlqEntry.getBody()
            );

        // Parse the stored payload
        Object payload = parsePayload(dlqEntry.getPayload());

        // Attempt to send
        boolean success = channelSender.sendToChannel(channel, message, payload, dlqEntry);

        if (success) {
            resolveDlqOnSuccess(dlqEntry);
        } else {
            String reason = channel.getLastFailureReason();
            updateDlqFailure(dlqEntry, reason != null ? reason : "Retry delivery failed");
        }

        return success;
    }

    /**
     * Handles a delivery failure by recording it to DLQ or updating existing entry.
     *
     * If this is a new failure, records a DLQ entry.
     * If this is a retry failure, updates the existing DLQ entry.
     *
     * @param channel the notification channel
     * @param message the rendered notification message
     * @param payload the payload that failed
     * @param existingDlq optional existing DLQ entry (for retries)
     * @param reason the failure reason
     */
    public void handleDeliveryFailure(
        NotificationChannelEntity channel,
        NotificationTemplateRenderer.NotificationMessage message,
        Object payload,
        NotificationDlqEntity existingDlq,
        String reason
    ) {
        if (existingDlq == null) {
            recordDlq(channel, message, payload, reason);
        } else {
            updateDlqFailure(existingDlq, reason);
        }
    }

    /**
     * Parses a JSON payload string back into an object.
     *
     * Attempts to parse as JSON Map, falls back to raw string if parsing fails.
     *
     * @param payload the JSON payload string
     * @return parsed Map or original string, or empty map if null/blank
     */
    public Object parsePayload(String payload) {
        if (payload == null || payload.isBlank()) {
            return new LinkedHashMap<>();
        }
        try {
            return objectMapper.readValue(payload, Map.class);
        } catch (Exception e) {
            return payload;
        }
    }

    /**
     * Converts an object payload to a JSON string.
     *
     * Handles null, String, and general objects.
     *
     * @param payload the payload object
     * @return the JSON string representation
     */
    public String toPayloadJson(Object payload) {
        if (payload == null) {
            return null;
        }
        if (payload instanceof String str) {
            return str;
        }
        try {
            return objectMapper.writeValueAsString(payload);
        } catch (Exception e) {
            return payload.toString();
        }
    }

    /**
     * Trims a string to a maximum length.
     *
     * @param str the string to trim
     * @param maxLen the maximum length
     * @return the trimmed string, or null if input is null
     */
    private static String trimToMax(String str, int maxLen) {
        if (str == null) {
            return null;
        }
        return str.length() <= maxLen ? str : str.substring(0, maxLen);
    }
}
