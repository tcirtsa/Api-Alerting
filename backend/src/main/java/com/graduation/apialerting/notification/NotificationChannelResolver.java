package com.graduation.apialerting.notification;

import com.graduation.apialerting.alert.AlertEntity;
import com.graduation.apialerting.api.ApiEndpointEntity;
import org.springframework.stereotype.Service;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Service responsible for resolving which notification channels should receive alerts.
 *
 * Determines the target channels based on routing rules, alert properties, and endpoint configuration.
 */
@Service
public class NotificationChannelResolver {

    private final NotificationChannelRepository channelRepository;
    private final NotificationRoutingRuleRepository routingRuleRepository;

    public NotificationChannelResolver(
            NotificationChannelRepository channelRepository,
            NotificationRoutingRuleRepository routingRuleRepository
    ) {
        this.channelRepository = channelRepository;
        this.routingRuleRepository = routingRuleRepository;
    }

    /**
     * Resolves the notification channels for a single alert.
     *
     * Uses routing rules to determine which channels should receive this alert.
     * If no routing rules are enabled, returns all enabled channels as fallback.
     *
     * @param alert the alert entity
     * @param api the API endpoint that triggered the alert
     * @return list of notification channels that should receive this alert
     */
    public List<NotificationChannelEntity> resolveChannelsForAlert(
            AlertEntity alert,
            ApiEndpointEntity api
    ) {
        List<NotificationRoutingRuleEntity> rules =
            routingRuleRepository.findByEnabledTrueOrderByIdDesc();

        if (!rules.isEmpty()) {
            Set<Long> channelIds = new LinkedHashSet<>();
            for (NotificationRoutingRuleEntity rule : rules) {
                if (rule.getChannelId() == null) {
                    continue;
                }
                if (matchesRule(rule, alert, api)) {
                    channelIds.add(rule.getChannelId());
                }
            }
            if (!channelIds.isEmpty()) {
                return channelRepository
                    .findAllById(channelIds)
                    .stream()
                    .filter(NotificationChannelEntity::isEnabled)
                    .toList();
            }
            return List.of();
        }

        // Fallback: use all enabled channels if no rules are configured
        return channelRepository.findByEnabledTrue();
    }

    /**
     * Resolves the notification channels for multiple alerts (batch).
     *
     * Uses routing rules to determine which channels should receive these alerts.
     * If any alert matches a rule, the associated channel is included.
     * If no routing rules are enabled, returns all enabled channels as fallback.
     *
     * @param alerts list of alert entities
     * @param api the API endpoint that triggered the alerts
     * @return list of notification channels that should receive these alerts
     */
    public List<NotificationChannelEntity> resolveChannelsForAlerts(
            List<AlertEntity> alerts,
            ApiEndpointEntity api
    ) {
        List<NotificationRoutingRuleEntity> rules =
            routingRuleRepository.findByEnabledTrueOrderByIdDesc();

        if (!rules.isEmpty()) {
            Set<Long> channelIds = new LinkedHashSet<>();
            for (NotificationRoutingRuleEntity rule : rules) {
                if (rule.getChannelId() == null) {
                    continue;
                }

                // Check if any alert matches this rule
                boolean matched = false;
                for (AlertEntity alert : alerts) {
                    if (matchesRule(rule, alert, api)) {
                        matched = true;
                        break;
                    }
                }

                if (matched) {
                    channelIds.add(rule.getChannelId());
                }
            }

            if (!channelIds.isEmpty()) {
                return channelRepository
                    .findAllById(channelIds)
                    .stream()
                    .filter(NotificationChannelEntity::isEnabled)
                    .toList();
            }
            return List.of();
        }

        // Fallback: use all enabled channels if no rules are configured
        return channelRepository.findByEnabledTrue();
    }

    /**
     * Checks if an alert matches a routing rule.
     *
     * An alert matches a rule if:
     * - The rule's service name (if set) matches the API's service name
     * - The rule's environment (if set) matches the API's environment
     * - The rule's template type (if set) matches the alert's template type
     *
     * @param rule the routing rule to check
     * @param alert the alert to check
     * @param api the API endpoint associated with the alert
     * @return true if the alert matches the rule, false otherwise
     */
    public boolean matchesRule(
            NotificationRoutingRuleEntity rule,
            AlertEntity alert,
            ApiEndpointEntity api
    ) {
        // Check service name filter
        if (!isBlank(rule.getServiceName()) &&
            !rule.getServiceName().equals(api.getServiceName())) {
            return false;
        }

        // Check environment filter
        if (!isBlank(rule.getEnvironment()) &&
            !rule.getEnvironment().equals(api.getEnvironment())) {
            return false;
        }

        // Check template type filter
        if (rule.getTemplateType() != null &&
            rule.getTemplateType() != alert.getTemplateType()) {
            return false;
        }

        return true;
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
}
