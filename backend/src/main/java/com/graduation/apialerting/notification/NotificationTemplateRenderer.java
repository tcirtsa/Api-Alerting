package com.graduation.apialerting.notification;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.graduation.apialerting.policy.PolicyTemplateType;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Service responsible for rendering notification messages from templates.
 * Handles template resolution, placeholder substitution, and default template generation.
 */
@Service
public class NotificationTemplateRenderer {

    private final NotificationTemplateRepository templateRepository;
    private final ObjectMapper objectMapper;

    public NotificationTemplateRenderer(
            NotificationTemplateRepository templateRepository,
            ObjectMapper objectMapper
    ) {
        this.templateRepository = templateRepository;
        this.objectMapper = objectMapper;
    }

    /**
     * Renders a complete notification message based on event type and context.
     *
     * @param eventType       the notification event type
     * @param templateType    the policy template type (may be null for TEST events)
     * @param context         the context variables for template substitution
     * @return a NotificationMessage with rendered title, body, and format
     */
    public NotificationMessage renderMessage(
            NotificationEventType eventType,
            PolicyTemplateType templateType,
            Map<String, Object> context
    ) {
        Optional<NotificationTemplateEntity> templateOpt = templateRepository
                .findFirstByEventTypeAndEnabledTrueOrderByIdDesc(eventType);
        NotificationTemplateEntity template = templateOpt.orElse(null);

        NotificationTemplateFormat format = template == null
                ? NotificationTemplateFormat.MARKDOWN
                : template.getFormat();
        String titleTemplate = template == null ? null : template.getTitleTemplate();
        String bodyTemplate = template == null ? null : template.getBodyTemplate();

        if (titleTemplate == null || titleTemplate.isBlank()) {
            titleTemplate = defaultTitleTemplate(eventType);
        }
        if (bodyTemplate == null || bodyTemplate.isBlank()) {
            bodyTemplate = defaultBodyTemplate(eventType);
        }

        String title = renderTemplate(titleTemplate, context);
        String body = renderTemplate(bodyTemplate, context);
        return new NotificationMessage(eventType, templateType, format, title, body);
    }

    /**
     * Renders a template string by replacing placeholders with context values.
     * Placeholders are in the format {{key}}.
     *
     * @param template the template string
     * @param context  the context variables for substitution
     * @return the rendered string
     */
    public String renderTemplate(String template, Map<String, Object> context) {
        if (template == null) {
            return null;
        }
        String rendered = template;
        for (Map.Entry<String, Object> entry : context.entrySet()) {
            String token = "{{" + entry.getKey() + "}}";
            String value = entry.getValue() == null ? "" : entry.getValue().toString();
            rendered = rendered.replace(token, value);
        }
        return rendered;
    }

    /**
     * Gets the default title template for a given event type.
     *
     * @param eventType the notification event type
     * @return the default title template string
     */
    public String defaultTitleTemplate(NotificationEventType eventType) {
        return switch (eventType) {
            case TEST -> "通知测试: {{channelName}}";
            case ALERT_TRIGGERED -> "[{{serviceName}}] 告警触发 {{httpMethod}} {{route}}";
            case ALERT_TRIGGERED_BATCH -> "[{{serviceName}}] 告警聚合 {{httpMethod}} {{route}} ({{alertCount}})";
        };
    }

    /**
     * Gets the default body template for a given event type.
     *
     * @param eventType the notification event type
     * @return the default body template string
     */
    public String defaultBodyTemplate(NotificationEventType eventType) {
        return switch (eventType) {
            case TEST -> "这是一个通知测试消息。\n时间: {{time}}\n渠道: {{channelName}}";
            case ALERT_TRIGGERED -> "服务: {{serviceName}}\n环境: {{environment}}\n接口: {{httpMethod}} {{route}}\n策略: {{templateType}}\n状态: {{status}}\n告警: {{title}}\n详情: {{details}}\n触发次数: {{triggerCount}}\n首次: {{firstTriggeredAt}}\n最后: {{lastTriggeredAt}}\n冷却: {{cooldownSeconds}} 秒";
            case ALERT_TRIGGERED_BATCH -> "服务: {{serviceName}}\n环境: {{environment}}\n接口: {{httpMethod}} {{route}}\n告警数量: {{alertCount}}\n模板: {{templateTypes}}\n{{alertSummary}}";
        };
    }

    /**
     * Builds a plain text representation of a notification message.
     *
     * @param message the notification message
     * @return the plain text representation
     */
    public String buildPlainText(NotificationMessage message) {
        String title = message.title();
        String body = message.body();
        if (isBlank(title)) {
            return fallbackText(body, "");
        }
        if (isBlank(body)) {
            return title;
        }
        return title + "\n" + body;
    }

    /**
     * Returns the value if it is not blank, otherwise returns the fallback.
     *
     * @param value    the value to check
     * @param fallback the fallback value if value is blank
     * @return the value or fallback
     */
    public String fallbackText(String value, String fallback) {
        if (value == null) {
            return fallback;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? fallback : trimmed;
    }

    /**
     * Parses a JSON string representing details into a Map or returns the raw string.
     *
     * @param detailsJson the JSON string
     * @return parsed Map or original string, or null if blank
     */
    public Object parseDetailsJson(String detailsJson) {
        if (detailsJson == null || detailsJson.isBlank()) {
            return null;
        }
        try {
            return objectMapper.readValue(detailsJson, Map.class);
        } catch (Exception e) {
            return detailsJson;
        }
    }

    /**
     * Checks if a string is null or blank.
     *
     * @param value the string to check
     * @return true if null or blank, false otherwise
     */
    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    /**
     * Record representing a rendered notification message.
     */
    public record NotificationMessage(
            NotificationEventType eventType,
            PolicyTemplateType templateType,
            NotificationTemplateFormat format,
            String title,
            String body
    ) {
    }
}
