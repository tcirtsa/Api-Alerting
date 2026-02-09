package com.graduation.apialerting.notification;

import com.graduation.apialerting.alert.AlertEntity;
import com.graduation.apialerting.api.ApiEndpointEntity;
import com.graduation.apialerting.policy.PolicyEntity;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Service;

/**
 * Orchestrator service for dispatching notifications.
 *
 * Coordinates the workflow of rendering messages, resolving channels,
 * and sending notifications. Delegates actual sending to NotificationChannelSender
 * and DLQ handling to NotificationDlqHandler.
 *
 * This service is kept focused on orchestration and policy logic,
 * with domain-specific logic delegated to specialized services.
 */
@Service
public class NotificationDispatcherService {

    private static final long FAILURE_BACKOFF_SECONDS = 60;

    private final NotificationChannelRepository channelRepository;
    private final NotificationTemplateRenderer templateRenderer;
    private final NotificationChannelResolver channelResolver;
    private final NotificationChannelSender channelSender;
    private final NotificationDlqHandler dlqHandler;

    public NotificationDispatcherService(
        NotificationChannelRepository channelRepository,
        NotificationTemplateRenderer templateRenderer,
        NotificationChannelResolver channelResolver,
        NotificationChannelSender channelSender,
        NotificationDlqHandler dlqHandler
    ) {
        this.channelRepository = channelRepository;
        this.templateRenderer = templateRenderer;
        this.channelResolver = channelResolver;
        this.channelSender = channelSender;
        this.dlqHandler = dlqHandler;
    }

    /**
     * Sends a test notification to a channel.
     *
     * Used to validate channel configuration by sending a simple test message.
     *
     * @param channel the notification channel
     * @return true if test notification succeeded, false otherwise
     */
    public boolean sendTest(NotificationChannelEntity channel) {
        Instant now = Instant.now();
        Map<String, Object> context = new LinkedHashMap<>();
        context.put("event", NotificationEventType.TEST.name());
        context.put("time", now.toString());
        context.put("channelId", channel.getId());
        context.put("channelName", channel.getName());

        NotificationTemplateRenderer.NotificationMessage message =
            templateRenderer.renderMessage(
                NotificationEventType.TEST,
                null,
                context
            );

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("event", message.eventType().name());
        payload.put("format", message.format().name());
        payload.put("title", message.title());
        payload.put("body", message.body());
        payload.put("t", now.toString());
        payload.put("channelId", channel.getId());
        payload.put("channelName", channel.getName());

        boolean ok = channelSender.sendToChannel(channel, message, payload, null);
        if (!ok) {
            String reason = channel.getLastFailureReason();
            dlqHandler.handleDeliveryFailure(
                channel,
                message,
                payload,
                null,
                reason != null ? reason : "Test delivery failed"
            );
        }
        return ok;
    }

    /**
     * Sends an alert notification to a channel.
     *
     * Renders the alert message and sends it to the specified channel.
     * Used when dispatching individual alerts.
     *
     * @param channel the notification channel
     * @param alert the alert entity
     * @param policy the policy entity
     * @param api the API endpoint entity
     * @return true if sending succeeded, false otherwise
     */
    public boolean sendAlert(
        NotificationChannelEntity channel,
        AlertEntity alert,
        PolicyEntity policy,
        ApiEndpointEntity api
    ) {
        Instant now = Instant.now();
        Object detailsJson = templateRenderer.parseDetailsJson(
            alert.getDetailsJson()
        );

        Map<String, Object> context = new LinkedHashMap<>();
        context.put("event", NotificationEventType.ALERT_TRIGGERED.name());
        context.put("time", now.toString());
        context.put("channelId", channel.getId());
        context.put("channelName", channel.getName());
        context.put("alertId", alert.getId());
        context.put("policyId", alert.getPolicyId());
        context.put("subscriptionId", alert.getSubscriptionId());
        context.put("apiEndpointId", alert.getApiEndpointId());
        context.put("serviceName", api.getServiceName());
        context.put("environment", api.getEnvironment());
        context.put("httpMethod", api.getHttpMethod());
        context.put("route", api.getRoute());
        context.put(
            "templateType",
            alert.getTemplateType() != null
                ? alert.getTemplateType().name()
                : ""
        );
        context.put(
            "status",
            alert.getStatus() != null ? alert.getStatus().name() : ""
        );
        context.put("title", alert.getTitle());
        context.put(
            "details",
            detailsJson != null ? detailsJson.toString() : ""
        );
        context.put("triggerCount", alert.getTriggerCount());
        context.put(
            "firstTriggeredAt",
            alert.getFirstTriggeredAt() != null
                ? alert.getFirstTriggeredAt().toString()
                : ""
        );
        context.put(
            "lastTriggeredAt",
            alert.getLastTriggeredAt() != null
                ? alert.getLastTriggeredAt().toString()
                : ""
        );
        context.put(
            "cooldownSeconds",
            policy != null ? policy.getCooldownSeconds() : 0
        );

        NotificationTemplateRenderer.NotificationMessage message =
            templateRenderer.renderMessage(
                NotificationEventType.ALERT_TRIGGERED,
                alert.getTemplateType(),
                context
            );

        Map<String, Object> payload = buildAlertPayload(alert);
        payload.put("event", message.eventType().name());
        payload.put("format", message.format().name());
        payload.put("title", message.title());
        payload.put("body", message.body());
        payload.put("channelId", channel.getId());
        payload.put("channelName", channel.getName());

        boolean ok = channelSender.sendToChannel(channel, message, payload, null);
        if (!ok) {
            String reason = channel.getLastFailureReason();
            dlqHandler.handleDeliveryFailure(
                channel,
                message,
                payload,
                null,
                reason != null ? reason : "Alert delivery failed"
            );
        }
        return ok;
    }

    /**
     * Dispatches an alert to all resolved channels.
     *
     * Resolves the appropriate channels using routing rules,
     * checks failure backoff, and sends the alert to each channel.
     *
     * @param alert the alert entity
     * @param policy the policy entity
     * @param api the API endpoint entity
     * @return true if at least one channel received the alert, false otherwise
     */
    public boolean dispatchAlert(
        AlertEntity alert,
        PolicyEntity policy,
        ApiEndpointEntity api
    ) {
        List<NotificationChannelEntity> channels =
            channelResolver.resolveChannelsForAlert(alert, api);
        Instant now = Instant.now();
        boolean anySent = false;

        for (NotificationChannelEntity channel : channels) {
            if (channelSender.shouldSkipDueToFailureBackoff(channel, now)) {
                continue;
            }
            if (sendAlert(channel, alert, policy, api)) {
                anySent = true;
            }
        }

        return anySent;
    }

    /**
     * Dispatches a batch of alerts to all resolved channels.
     *
     * Aggregates multiple alerts into a single batch notification,
     * resolves the appropriate channels, and sends to each channel.
     *
     * @param alerts list of alert entities
     * @param api the API endpoint entity
     * @return true if at least one channel received the batch, false otherwise
     */
    public boolean dispatchAlertBatch(
        List<AlertEntity> alerts,
        ApiEndpointEntity api
    ) {
        if (alerts == null || alerts.isEmpty()) {
            return false;
        }

        List<NotificationChannelEntity> channels =
            channelResolver.resolveChannelsForAlerts(alerts, api);
        if (channels.isEmpty()) {
            return false;
        }

        Instant now = Instant.now();
        AlertEntity primary = alerts.get(0);

        // Build aggregated context
        List<Long> alertIds = new ArrayList<>();
        List<Map<String, Object>> alertPayloads = new ArrayList<>();
        Set<String> templateTypes = new LinkedHashSet<>();
        StringBuilder summaryBuilder = new StringBuilder();
        StringBuilder alertIdBuilder = new StringBuilder();

        for (AlertEntity alert : alerts) {
            if (alert.getId() != null) {
                alertIds.add(alert.getId());
                if (alertIdBuilder.length() > 0) {
                    alertIdBuilder.append(", ");
                }
                alertIdBuilder.append(alert.getId());
            }
            if (alert.getTemplateType() != null) {
                templateTypes.add(alert.getTemplateType().name());
            }
            alertPayloads.add(buildAlertPayload(alert));

            String summaryLine = buildAlertSummaryLine(alert);
            if (!summaryLine.isBlank()) {
                if (summaryBuilder.length() > 0) {
                    summaryBuilder.append('\n');
                }
                summaryBuilder.append(summaryLine);
            }
        }

        String templateTypesText = String.join(", ", templateTypes);
        String alertIdsText = alertIdBuilder.toString();
        String alertSummary = summaryBuilder.toString();

        Map<String, Object> baseContext = new LinkedHashMap<>();
        baseContext.put(
            "event",
            NotificationEventType.ALERT_TRIGGERED_BATCH.name()
        );
        baseContext.put("time", now.toString());
        baseContext.put("subscriptionId", primary.getSubscriptionId());
        baseContext.put("apiEndpointId", primary.getApiEndpointId());
        baseContext.put("serviceName", api.getServiceName());
        baseContext.put("environment", api.getEnvironment());
        baseContext.put("httpMethod", api.getHttpMethod());
        baseContext.put("route", api.getRoute());
        baseContext.put("alertCount", alerts.size());
        baseContext.put("alertIds", alertIdsText);
        baseContext.put("templateTypes", templateTypesText);
        baseContext.put("alertSummary", alertSummary);

        Map<String, Object> basePayload = new LinkedHashMap<>();
        basePayload.put(
            "event",
            NotificationEventType.ALERT_TRIGGERED_BATCH.name()
        );
        basePayload.put("alertCount", alerts.size());
        basePayload.put("alertIds", alertIds);
        basePayload.put("templateTypes", new ArrayList<>(templateTypes));
        basePayload.put("alerts", alertPayloads);
        basePayload.put("subscriptionId", primary.getSubscriptionId());
        basePayload.put("apiEndpointId", primary.getApiEndpointId());
        basePayload.put("serviceName", api.getServiceName());
        basePayload.put("environment", api.getEnvironment());
        basePayload.put("httpMethod", api.getHttpMethod());
        basePayload.put("route", api.getRoute());
        basePayload.put("summary", alertSummary);
        basePayload.put("t", now.toString());

        boolean anySent = false;
        for (NotificationChannelEntity channel : channels) {
            if (channelSender.shouldSkipDueToFailureBackoff(channel, now)) {
                continue;
            }

            Map<String, Object> context = new LinkedHashMap<>(baseContext);
            context.put("channelId", channel.getId());
            context.put("channelName", channel.getName());

            NotificationTemplateRenderer.NotificationMessage message =
                templateRenderer.renderMessage(
                    NotificationEventType.ALERT_TRIGGERED_BATCH,
                    null,
                    context
                );

            Map<String, Object> payload = new LinkedHashMap<>(basePayload);
            payload.put("event", message.eventType().name());
            payload.put("format", message.format().name());
            payload.put("title", message.title());
            payload.put("body", message.body());
            payload.put("channelId", channel.getId());
            payload.put("channelName", channel.getName());

            boolean ok = channelSender.sendToChannel(channel, message, payload, null);
            if (ok) {
                anySent = true;
            } else {
                String reason = channel.getLastFailureReason();
                dlqHandler.handleDeliveryFailure(
                    channel,
                    message,
                    payload,
                    null,
                    reason != null ? reason : "Batch delivery failed"
                );
            }
        }

        return anySent;
    }

    /**
     * Retries sending a notification from the DLQ.
     *
     * Delegates to the DLQ handler to manage the retry process
     * and update the DLQ entry status.
     *
     * @param dlqEntry the DLQ entry to retry
     * @return true if retry succeeded, false otherwise
     */
    public boolean retryDlq(NotificationDlqEntity dlqEntry) {
        return dlqHandler.retryDlq(dlqEntry);
    }

    /**
     * Builds the payload for an alert notification.
     *
     * Extracts the alert's key information and formats it for sending.
     *
     * @param alert the alert entity
     * @return the alert payload
     */
    private Map<String, Object> buildAlertPayload(AlertEntity alert) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("alertId", alert.getId());
        payload.put("subscriptionId", alert.getSubscriptionId());
        payload.put("apiEndpointId", alert.getApiEndpointId());
        payload.put("policyId", alert.getPolicyId());
        payload.put(
            "status",
            alert.getStatus() != null ? alert.getStatus().name() : ""
        );
        payload.put(
            "templateType",
            alert.getTemplateType() != null
                ? alert.getTemplateType().name()
                : ""
        );
        payload.put("title", alert.getTitle());
        payload.put("active", alert.isActive());
        payload.put("details", alert.getDetails());
        payload.put("firstTriggeredAt", alert.getFirstTriggeredAt());
        payload.put("lastTriggeredAt", alert.getLastTriggeredAt());
        payload.put("triggerCount", alert.getTriggerCount());
        payload.put("lastNotifiedAt", alert.getLastNotifiedAt());
        payload.put("ackedAt", alert.getAckedAt());
        payload.put("resolvedAt", alert.getResolvedAt());
        return payload;
    }

    /**
     * Builds a summary line for an alert.
     *
     * Creates a human-readable one-line summary of the alert.
     *
     * @param alert the alert entity
     * @return the summary line
     */
    private String buildAlertSummaryLine(AlertEntity alert) {
        if (alert.getTitle() == null || alert.getTitle().isBlank()) {
            return "";
        }
        StringBuilder line = new StringBuilder();
        line.append("Alert #").append(alert.getId()).append(": ");
        line.append(alert.getTitle());
        if (alert.getTriggerCount() > 0) {
            line
                .append(" (")
                .append(alert.getTriggerCount())
                .append(" triggers)");
        }
        return line.toString();
    }
}
