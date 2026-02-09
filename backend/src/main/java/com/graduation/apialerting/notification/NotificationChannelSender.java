package com.graduation.apialerting.notification;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.mail.Authenticator;
import jakarta.mail.Message;
import jakarta.mail.PasswordAuthentication;
import jakarta.mail.Session;
import jakarta.mail.Transport;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Properties;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

/**
 * Service responsible for sending notifications to channels.
 *
 * Handles the actual delivery of notifications via email and webhook endpoints.
 * Manages retry logic, failure backoff, and records success/failure states.
 */
@Service
public class NotificationChannelSender {

    private static final long FAILURE_BACKOFF_SECONDS = 60;
    private static final int MAX_WEBHOOK_ATTEMPTS = 3;
    private static final long INITIAL_WEBHOOK_DELAY_MS = 200;

    private final NotificationChannelRepository channelRepository;
    private final NotificationTemplateRenderer templateRenderer;
    private final RestClient restClient;
    private final ObjectMapper objectMapper;

    public NotificationChannelSender(
        NotificationChannelRepository channelRepository,
        NotificationTemplateRenderer templateRenderer,
        RestClient.Builder builder,
        ObjectMapper objectMapper
    ) {
        this.channelRepository = channelRepository;
        this.templateRenderer = templateRenderer;
        this.restClient = builder.build();
        this.objectMapper = objectMapper;
    }

    /**
     * Sends a notification to a channel.
     *
     * Dispatches the message via the appropriate channel type (email or webhook).
     * Records success or failure and handles retry logic.
     *
     * @param channel the notification channel
     * @param message the rendered notification message
     * @param payload the payload to send
     * @param existingDlq optional existing DLQ entry for retries
     * @return true if delivery succeeded, false otherwise
     */
    public boolean sendToChannel(
        NotificationChannelEntity channel,
        NotificationTemplateRenderer.NotificationMessage message,
        Object payload,
        NotificationDlqEntity existingDlq
    ) {
        NotificationChannelType type = channel.getType();
        if (type == null) {
            recordFailure(channel, "Channel type is missing");
            return false;
        }

        if (type == NotificationChannelType.EMAIL) {
            return sendEmail(channel, message, payload);
        }

        return sendWebhook(channel, message, payload, type);
    }

    /**
     * Sends a webhook notification.
     *
     * Constructs the appropriate payload format for the webhook type,
     * performs retries with exponential backoff, and records the result.
     *
     * @param channel the webhook channel
     * @param message the rendered notification message
     * @param payload the base payload
     * @param type the webhook channel type
     * @return true if delivery succeeded, false otherwise
     */
    private boolean sendWebhook(
        NotificationChannelEntity channel,
        NotificationTemplateRenderer.NotificationMessage message,
        Object payload,
        NotificationChannelType type
    ) {
        Object webhookPayload = buildWebhookPayload(type, message, payload);
        if (webhookPayload == null) {
            recordFailure(channel, "Unsupported channel type: " + type);
            return false;
        }

        String url = channel.getWebhookUrl();
        if (url == null || url.isBlank()) {
            recordFailure(channel, "webhookUrl is blank");
            return false;
        }

        Exception lastError = null;
        long delayMs = INITIAL_WEBHOOK_DELAY_MS;

        for (int attempt = 1; attempt <= MAX_WEBHOOK_ATTEMPTS; attempt++) {
            try {
                restClient
                    .post()
                    .uri(url)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(webhookPayload)
                    .retrieve()
                    .toBodilessEntity();
                recordSuccess(channel);
                return true;
            } catch (Exception e) {
                lastError = e;

                if (attempt < MAX_WEBHOOK_ATTEMPTS) {
                    try {
                        Thread.sleep(delayMs);
                    } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                        break;
                    }
                    delayMs *= 2;
                }
            }
        }

        recordFailure(channel, buildFailureReason(lastError));
        return false;
    }

    /**
     * Sends an email notification.
     *
     * Validates SMTP configuration, builds the email message,
     * and sends via the configured SMTP server.
     *
     * @param channel the email channel
     * @param message the rendered notification message
     * @param payload the payload (unused for email)
     * @return true if delivery succeeded, false otherwise
     */
    private boolean sendEmail(
        NotificationChannelEntity channel,
        NotificationTemplateRenderer.NotificationMessage message,
        Object payload
    ) {
        String host = channel.getSmtpHost();
        Integer port = channel.getSmtpPort();
        String from = channel.getSmtpFrom();
        String to = channel.getSmtpTo();

        if (isBlank(host)) {
            recordFailure(channel, "smtpHost is blank");
            return false;
        }
        if (port == null || port <= 0) {
            recordFailure(channel, "smtpPort is invalid");
            return false;
        }
        if (isBlank(from)) {
            recordFailure(channel, "smtpFrom is blank");
            return false;
        }
        if (isBlank(to)) {
            recordFailure(channel, "smtpTo is blank");
            return false;
        }

        String username = channel.getSmtpUsername();
        String password = channel.getSmtpPassword();
        boolean useTls = channel.getSmtpUseTls() == null || channel.getSmtpUseTls();
        boolean hasAuth = !isBlank(username);

        Properties props = new Properties();
        props.put("mail.smtp.host", host);
        props.put("mail.smtp.port", String.valueOf(port));
        if (useTls) {
            props.put("mail.smtp.starttls.enable", "true");
            if (port == 465) {
                props.put("mail.smtp.ssl.enable", "true");
            }
        }
        if (hasAuth) {
            props.put("mail.smtp.auth", "true");
        }

        Session session = hasAuth
            ? Session.getInstance(
                  props,
                  new Authenticator() {
                      @Override
                      protected PasswordAuthentication getPasswordAuthentication() {
                          return new PasswordAuthentication(
                              username,
                              password == null ? "" : password
                          );
                      }
                  }
              )
            : Session.getInstance(props);

        try {
            MimeMessage mail = new MimeMessage(session);
            mail.setFrom(new InternetAddress(from));
            mail.setRecipients(
                Message.RecipientType.TO,
                InternetAddress.parse(to)
            );
            mail.setSubject(
                fallbackText(message.title(), "API Alerting Notification"),
                "UTF-8"
            );
            mail.setText(
                fallbackText(message.body(), ""),
                "UTF-8"
            );
            Transport.send(mail);
            recordSuccess(channel);
            return true;
        } catch (Exception e) {
            recordFailure(channel, buildFailureReason(e));
            return false;
        }
    }

    /**
     * Builds the appropriate webhook payload for the given channel type.
     *
     * Different webhook providers expect different payload formats.
     * This method transforms the message into the correct format.
     *
     * @param type the webhook channel type
     * @param message the rendered notification message
     * @param payload the base payload (for generic webhooks)
     * @return the formatted payload, or null if type is unsupported
     */
    public Object buildWebhookPayload(
        NotificationChannelType type,
        NotificationTemplateRenderer.NotificationMessage message,
        Object payload
    ) {
        if (type == NotificationChannelType.WEBHOOK) {
            return payload;
        }

        String text = templateRenderer.buildPlainText(message);
        Map<String, Object> body = new LinkedHashMap<>();

        switch (type) {
            case FEISHU_WEBHOOK -> {
                body.put("msg_type", "text");
                Map<String, Object> content = new LinkedHashMap<>();
                content.put("text", text);
                body.put("content", content);
            }
            case DINGTALK_WEBHOOK -> {
                body.put("msgtype", "text");
                Map<String, Object> content = new LinkedHashMap<>();
                content.put("content", text);
                body.put("text", content);
            }
            case WECHAT_WORK_WEBHOOK -> {
                body.put("msgtype", "text");
                Map<String, Object> content = new LinkedHashMap<>();
                content.put("content", text);
                body.put("text", content);
            }
            case SLACK_WEBHOOK -> body.put("text", text);
            case TEAMS_WEBHOOK -> {
                body.put("title", message.title());
                body.put("text", text);
            }
            default -> {
                return null;
            }
        }
        return body;
    }

    /**
     * Checks if the channel should be skipped due to failure backoff.
     *
     * Prevents hammering a failing channel by implementing exponential backoff.
     * Skips sending if the last failure was too recent.
     *
     * @param channel the notification channel
     * @param now the current instant
     * @return true if the channel should be skipped, false otherwise
     */
    public boolean shouldSkipDueToFailureBackoff(
        NotificationChannelEntity channel,
        Instant now
    ) {
        Instant lastFailure = channel.getLastFailureAt();
        if (lastFailure == null) {
            return false;
        }
        long secondsSinceFailure = now.getEpochSecond() - lastFailure.getEpochSecond();
        return secondsSinceFailure < FAILURE_BACKOFF_SECONDS;
    }

    /**
     * Records a successful delivery.
     *
     * Updates the channel's last success timestamp and clears the failure reason.
     *
     * @param channel the notification channel
     */
    private void recordSuccess(NotificationChannelEntity channel) {
        channel.setLastSuccessAt(Instant.now());
        channel.setLastFailureReason(null);
        channelRepository.save(channel);
    }

    /**
     * Records a delivery failure.
     *
     * Updates the channel's failure timestamp and records the reason.
     *
     * @param channel the notification channel
     * @param reason the failure reason
     */
    private void recordFailure(NotificationChannelEntity channel, String reason) {
        channel.setLastFailureAt(Instant.now());
        channel.setLastFailureReason(trimToMax(reason, 2048));
        channelRepository.save(channel);
    }

    /**
     * Returns the value if not blank, otherwise returns the fallback.
     *
     * @param value the value to check
     * @param fallback the fallback value
     * @return the value or fallback
     */
    private String fallbackText(String value, String fallback) {
        if (value == null) {
            return fallback;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? fallback : trimmed;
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
     * Builds a human-readable failure reason from an exception.
     *
     * @param e the exception
     * @return the failure reason string
     */
    private static String buildFailureReason(Exception e) {
        if (e == null) {
            return "Unknown error";
        }
        String message = e.getMessage();
        if (message != null && !message.isBlank()) {
            return e.getClass().getSimpleName() + ": " + message;
        }
        return e.getClass().getSimpleName();
    }

    /**
     * Trims a string to a maximum length.
     *
     * @param str the string to trim
     * @param maxLen the maximum length
     * @return the trimmed string
     */
    private static String trimToMax(String str, int maxLen) {
        if (str == null) {
            return null;
        }
        return str.length() <= maxLen ? str : str.substring(0, maxLen);
    }
}
