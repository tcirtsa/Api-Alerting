package com.graduation.apialerting.alert;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.graduation.apialerting.api.ApiEndpointEntity;
import com.graduation.apialerting.api.ApiEndpointRepository;
import com.graduation.apialerting.common.exception.ResourceNotFoundException;
import com.graduation.apialerting.subscription.MonitorSubscriptionEntity;
import com.graduation.apialerting.subscription.MonitorSubscriptionRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * 告警管理服务
 * 处理告警的查询、确认、解决等业务逻辑
 */
@Service
public class AlertManagementService {

    private static final Logger logger = LoggerFactory.getLogger(AlertManagementService.class);

    private final AlertRepository alertRepository;
    private final ApiEndpointRepository apiEndpointRepository;
    private final MonitorSubscriptionRepository monitorSubscriptionRepository;
    private final AlertEngineService alertEngineService;
    private final ObjectMapper objectMapper;

    public AlertManagementService(
            AlertRepository alertRepository,
            ApiEndpointRepository apiEndpointRepository,
            MonitorSubscriptionRepository monitorSubscriptionRepository,
            AlertEngineService alertEngineService,
            ObjectMapper objectMapper
    ) {
        this.alertRepository = alertRepository;
        this.apiEndpointRepository = apiEndpointRepository;
        this.monitorSubscriptionRepository = monitorSubscriptionRepository;
        this.alertEngineService = alertEngineService;
        this.objectMapper = objectMapper;
    }

    /**
     * 获取告警列表
     *
     * @param status 告警状态（可选）
     * @param active 是否活跃（可选）
     * @param subscriptionId 订阅ID（可选）
     * @param apiEndpointId API端点ID（可选）
     * @return 告警响应列表
     */
    public List<AlertController.AlertResponse> listAlerts(
            AlertStatus status,
            Boolean active,
            Long subscriptionId,
            Long apiEndpointId
    ) {
        logger.debug(
            "Listing alerts - status: {}, active: {}, subscriptionId: {}, apiEndpointId: {}",
            status, active, subscriptionId, apiEndpointId
        );

        List<AlertEntity> entities = alertRepository.findAll(
            Sort.by(Sort.Direction.DESC, "lastTriggeredAt")
        );

        List<AlertController.AlertResponse> data = entities.stream()
                .filter(a -> status == null || a.getStatus() == status)
                .filter(a -> active == null || a.isActive() == active)
                .filter(a -> subscriptionId == null || subscriptionId.equals(a.getSubscriptionId()))
                .filter(a -> apiEndpointId == null || apiEndpointId.equals(a.getApiEndpointId()))
                .map(this::toResponse)
                .toList();

        logger.debug("Found {} alerts matching criteria", data.size());
        return data;
    }

    /**
     * 立即评估所有告警
     */
    public void evaluateAlertsNow() {
        logger.info("Manually triggering alert evaluation");
        alertEngineService.evaluateAll();
        logger.info("Alert evaluation completed");
    }

    /**
     * 确认告警
     *
     * @param id 告警ID
     */
    @Transactional
    public void acknowledgeAlert(Long id) {
        logger.info("Acknowledging alert with id: {}", id);

        AlertEntity entity = alertRepository.findById(id)
                .orElseThrow(() -> {
                    logger.warn("Alert not found with id: {}", id);
                    return new ResourceNotFoundException("告警不存在，ID: " + id);
                });

        if (entity.getStatus() == AlertStatus.RESOLVED) {
            logger.info("Alert {} is already resolved, no need to acknowledge", id);
            return;
        }

        entity.setStatus(AlertStatus.ACKED);
        entity.setAckedAt(Instant.now());
        alertRepository.save(entity);

        logger.info("Alert {} has been acknowledged at {}", id, entity.getAckedAt());
    }

    /**
     * 解决告警
     *
     * @param id 告警ID
     */
    @Transactional
    public void resolveAlert(Long id) {
        logger.info("Resolving alert with id: {}", id);

        AlertEntity entity = alertRepository.findById(id)
                .orElseThrow(() -> {
                    logger.warn("Alert not found with id: {}", id);
                    return new ResourceNotFoundException("告警不存在，ID: " + id);
                });

        if (entity.getStatus() == AlertStatus.RESOLVED) {
            logger.info("Alert {} is already resolved", id);
            return;
        }

        entity.setActive(false);
        entity.setStatus(AlertStatus.RESOLVED);
        entity.setResolvedAt(Instant.now());
        alertRepository.save(entity);

        logger.info("Alert {} has been resolved at {}", id, entity.getResolvedAt());
    }

    /**
     * 获取告警时间线
     *
     * @param status 告警状态（可选）
     * @param active 是否活跃（可选）
     * @param subscriptionId 订阅ID（可选）
     * @param apiEndpointId API端点ID（可选）
     * @param limit 结果数量限制
     * @return 告警时间线响应
     */
    public AlertController.TimelineResponse getTimelineAlerts(
            AlertStatus status,
            Boolean active,
            Long subscriptionId,
            Long apiEndpointId,
            int limit
    ) {
        logger.debug(
            "Getting alert timeline - status: {}, active: {}, subscriptionId: {}, apiEndpointId: {}, limit: {}",
            status, active, subscriptionId, apiEndpointId, limit
        );

        int cappedLimit = clamp(limit, 1, 50);
        int fetchSize = Math.min(cappedLimit * 5, 200);

        // 获取最近触发的告警
        List<AlertController.AlertResponse> triggered = alertRepository
                .findAll(PageRequest.of(0, fetchSize, Sort.by(Sort.Direction.DESC, "lastTriggeredAt")))
                .getContent()
                .stream()
                .filter(a -> status == null || a.getStatus() == status)
                .filter(a -> active == null || a.isActive() == active)
                .filter(a -> subscriptionId == null || subscriptionId.equals(a.getSubscriptionId()))
                .filter(a -> apiEndpointId == null || apiEndpointId.equals(a.getApiEndpointId()))
                .limit(cappedLimit)
                .map(this::toResponse)
                .toList();

        // 获取最近通知的告警
        List<AlertController.AlertResponse> notified = alertRepository
                .findByLastNotifiedAtIsNotNull(PageRequest.of(0, fetchSize, Sort.by(
                        Sort.Order.desc("lastNotifiedAt"),
                        Sort.Order.desc("id")
                )))
                .getContent()
                .stream()
                .filter(a -> status == null || a.getStatus() == status)
                .filter(a -> active == null || a.isActive() == active)
                .filter(a -> subscriptionId == null || subscriptionId.equals(a.getSubscriptionId()))
                .filter(a -> apiEndpointId == null || apiEndpointId.equals(a.getApiEndpointId()))
                .limit(cappedLimit)
                .map(this::toResponse)
                .toList();

        logger.debug("Retrieved {} triggered alerts and {} notified alerts", triggered.size(), notified.size());
        return new AlertController.TimelineResponse(triggered, notified);
    }

    /**
     * 将告警实体转换为响应对象
     *
     * @param a 告警实体
     * @return 告警响应
     */
    private AlertController.AlertResponse toResponse(AlertEntity a) {
        ApiEndpointEntity api = apiEndpointRepository.findById(a.getApiEndpointId()).orElse(null);
        MonitorSubscriptionEntity sub = monitorSubscriptionRepository.findById(a.getSubscriptionId()).orElse(null);

        return new AlertController.AlertResponse(
                a.getId(),
                a.getPolicyId(),
                a.getSubscriptionId(),
                sub != null ? sub.getName() : null,
                a.getApiEndpointId(),
                api != null ? api.getServiceName() : null,
                api != null ? api.getEnvironment() : null,
                api != null ? api.getHttpMethod() : null,
                api != null ? api.getRoute() : null,
                a.getTemplateType().name(),
                a.getStatus(),
                a.isActive(),
                a.getTitle(),
                a.getDetails(),
                parseDetailsJson(a.getDetailsJson()),
                a.getFirstTriggeredAt(),
                a.getLastTriggeredAt(),
                a.getTriggerCount(),
                a.getLastNotifiedAt(),
                a.getAckedAt(),
                a.getResolvedAt()
        );
    }

    /**
     * 解析告警详情JSON
     *
     * @param detailsJson JSON字符串
     * @return 解析后的Map对象
     */
    private Map<String, Object> parseDetailsJson(String detailsJson) {
        if (detailsJson == null || detailsJson.isBlank()) {
            return null;
        }
        try {
            return objectMapper.readValue(detailsJson, Map.class);
        } catch (Exception e) {
            logger.warn("Failed to parse details JSON", e);
            return null;
        }
    }

    /**
     * 限制值在指定范围内
     *
     * @param v 原值
     * @param min 最小值
     * @param max 最大值
     * @return 限制后的值
     */
    private static int clamp(int v, int min, int max) {
        return Math.max(min, Math.min(max, v));
    }
}
