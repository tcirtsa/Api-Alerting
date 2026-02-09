package com.graduation.apialerting.notification;

import com.graduation.apialerting.common.ApiResponse;
import com.graduation.apialerting.policy.PolicyTemplateType;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.data.domain.Sort;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.springframework.http.HttpStatus.NOT_FOUND;

@RestController
@RequestMapping("/api/v1/notification-routing-rules")
@Tag(name = "通知", description = "通知路由规则：将告警/策略事件按服务/环境/模板类型路由到指定通知通道")
public class NotificationRoutingRuleController {

    private final NotificationRoutingRuleRepository repository;
    private final NotificationChannelRepository channelRepository;

    public NotificationRoutingRuleController(
            NotificationRoutingRuleRepository repository,
            NotificationChannelRepository channelRepository
    ) {
        this.repository = repository;
        this.channelRepository = channelRepository;
    }

    @GetMapping
    @Operation(summary = "路由规则列表", description = "返回所有通知路由规则（按 id 倒序），并附带通道名称等展示信息。")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "成功"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = "服务器内部错误", content = @Content)
    })
    public ApiResponse<List<NotificationRoutingRuleResponse>> list() {
        List<NotificationRoutingRuleEntity> rules = repository.findAll(Sort.by(Sort.Direction.DESC, "id"));
        Map<Long, NotificationChannelEntity> channelMap = loadChannels(rules);

        List<NotificationRoutingRuleResponse> data = rules.stream()
                .map(rule -> NotificationRoutingRuleResponse.fromEntity(rule, channelMap.get(rule.getChannelId())))
                .toList();

        return ApiResponse.ok(data);
    }

    @PostMapping
    @Operation(summary = "创建路由规则", description = "创建一条通知路由规则（默认启用）。")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "成功"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "参数错误", content = @Content),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "通道不存在", content = @Content),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = "服务器内部错误", content = @Content)
    })
    public ApiResponse<NotificationRoutingRuleResponse> create(@Valid @RequestBody CreateNotificationRoutingRuleRequest request) {
        NotificationChannelEntity channel = resolveChannel(request.channelId());

        NotificationRoutingRuleEntity entity = new NotificationRoutingRuleEntity();
        applyRequest(entity, request, channel.getId());
        entity.setEnabled(true);

        NotificationRoutingRuleEntity saved = repository.save(entity);
        return ApiResponse.ok(NotificationRoutingRuleResponse.fromEntity(saved, channel));
    }

    @PutMapping("/{id}")
    @Operation(summary = "更新路由规则", description = "更新指定路由规则的匹配条件与目标通道。")
    @Parameter(name = "id", description = "规则 ID", required = true, example = "1")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "成功"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "参数错误", content = @Content),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "规则/通道不存在", content = @Content),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = "服务器内部错误", content = @Content)
    })
    public ApiResponse<NotificationRoutingRuleResponse> update(
            @PathVariable Long id,
            @Valid @RequestBody UpdateNotificationRoutingRuleRequest request
    ) {
        NotificationRoutingRuleEntity entity = repository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Routing rule not found"));
        NotificationChannelEntity channel = resolveChannel(request.channelId());
        applyRequest(entity, request, channel.getId());

        NotificationRoutingRuleEntity saved = repository.save(entity);
        return ApiResponse.ok(NotificationRoutingRuleResponse.fromEntity(saved, channel));
    }

    @PostMapping("/{id}/enable")
    @Operation(summary = "启用路由规则", description = "启用指定路由规则。")
    @Parameter(name = "id", description = "规则 ID", required = true, example = "1")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "成功"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "规则不存在", content = @Content),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = "服务器内部错误", content = @Content)
    })
    public ApiResponse<Void> enable(@PathVariable Long id) {
        NotificationRoutingRuleEntity entity = repository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Routing rule not found"));
        entity.setEnabled(true);
        repository.save(entity);
        return ApiResponse.ok();
    }

    @PostMapping("/{id}/disable")
    @Operation(summary = "停用路由规则", description = "停用指定路由规则。")
    @Parameter(name = "id", description = "规则 ID", required = true, example = "1")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "成功"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "规则不存在", content = @Content),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = "服务器内部错误", content = @Content)
    })
    public ApiResponse<Void> disable(@PathVariable Long id) {
        NotificationRoutingRuleEntity entity = repository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Routing rule not found"));
        entity.setEnabled(false);
        repository.save(entity);
        return ApiResponse.ok();
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "删除路由规则", description = "删除指定路由规则。")
    @Parameter(name = "id", description = "规则 ID", required = true, example = "1")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "成功"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "规则不存在", content = @Content),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = "服务器内部错误", content = @Content)
    })
    public ApiResponse<Void> delete(@PathVariable Long id) {
        NotificationRoutingRuleEntity entity = repository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Routing rule not found"));
        repository.delete(entity);
        return ApiResponse.ok();
    }

    private void applyRequest(NotificationRoutingRuleEntity entity, BaseNotificationRoutingRuleRequest request, Long channelId) {
        entity.setName(request.name());
        entity.setServiceName(request.serviceName());
        entity.setEnvironment(request.environment());
        entity.setTemplateType(request.templateType());
        entity.setChannelId(channelId);
    }

    private NotificationChannelEntity resolveChannel(Long channelId) {
        return channelRepository.findById(channelId)
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Channel not found"));
    }

    private Map<Long, NotificationChannelEntity> loadChannels(List<NotificationRoutingRuleEntity> rules) {
        Set<Long> channelIds = rules.stream()
                .map(NotificationRoutingRuleEntity::getChannelId)
                .filter(id -> id != null)
                .collect(java.util.stream.Collectors.toSet());
        if (channelIds.isEmpty()) {
            return Map.of();
        }
        List<NotificationChannelEntity> channels = channelRepository.findAllById(channelIds);
        Map<Long, NotificationChannelEntity> map = new LinkedHashMap<>();
        for (NotificationChannelEntity channel : channels) {
            map.put(channel.getId(), channel);
        }
        return map;
    }

    @Schema(description = "创建通知路由规则请求")
    public record CreateNotificationRoutingRuleRequest(
            @Size(max = 128)
            @Schema(description = "规则名称（可选）", example = "订单服务-生产-错误率告警")
            String name,
            @Size(max = 128)
            @Schema(description = "服务名过滤（可选）", example = "order-service")
            String serviceName,
            @Size(max = 64)
            @Schema(description = "环境名过滤（可选）", example = "prod")
            String environment,
            @Schema(description = "模板类型过滤（可选，通常为策略模板类型）", example = "ERROR_RATE_SPIKE")
            PolicyTemplateType templateType,
            @NotNull
            @Schema(description = "目标通道 ID", example = "1")
            Long channelId
    ) implements BaseNotificationRoutingRuleRequest {
    }

    @Schema(description = "更新通知路由规则请求")
    public record UpdateNotificationRoutingRuleRequest(
            @Size(max = 128)
            @Schema(description = "规则名称（可选）", example = "订单服务-生产-错误率告警")
            String name,
            @Size(max = 128)
            @Schema(description = "服务名过滤（可选）", example = "order-service")
            String serviceName,
            @Size(max = 64)
            @Schema(description = "环境名过滤（可选）", example = "prod")
            String environment,
            @Schema(description = "模板类型过滤（可选）", example = "ERROR_RATE_SPIKE")
            PolicyTemplateType templateType,
            @NotNull
            @Schema(description = "目标通道 ID", example = "1")
            Long channelId
    ) implements BaseNotificationRoutingRuleRequest {
    }

    private interface BaseNotificationRoutingRuleRequest {
        String name();

        String serviceName();

        String environment();

        PolicyTemplateType templateType();
    }

    @Schema(description = "通知路由规则响应")
    public record NotificationRoutingRuleResponse(
            @Schema(description = "规则 ID", example = "1") Long id,
            @Schema(description = "规则名称", example = "订单服务-生产-错误率告警") String name,
            @Schema(description = "服务名过滤（可为空）", example = "order-service") String serviceName,
            @Schema(description = "环境名过滤（可为空）", example = "prod") String environment,
            @Schema(description = "模板类型过滤（可为空）", example = "ERROR_RATE_SPIKE") PolicyTemplateType templateType,
            @Schema(description = "目标通道 ID", example = "1") Long channelId,
            @Schema(description = "目标通道名称", example = "飞书告警群") String channelName,
            @Schema(description = "是否启用", example = "true") boolean enabled,
            @Schema(description = "创建时间") Instant createdAt
    ) {
        public static NotificationRoutingRuleResponse fromEntity(
                NotificationRoutingRuleEntity entity,
                NotificationChannelEntity channel
        ) {
            return new NotificationRoutingRuleResponse(
                    entity.getId(),
                    entity.getName(),
                    entity.getServiceName(),
                    entity.getEnvironment(),
                    entity.getTemplateType(),
                    entity.getChannelId(),
                    channel == null ? null : channel.getName(),
                    entity.isEnabled(),
                    entity.getCreatedAt()
            );
        }
    }
}
