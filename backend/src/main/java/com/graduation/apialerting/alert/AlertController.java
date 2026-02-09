package com.graduation.apialerting.alert;

import com.graduation.apialerting.common.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.Parameters;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.NotNull;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 告警管理接口
 */
@RestController
@RequestMapping("/api/v1/alerts")
@Tag(name = "告警管理", description = "告警的查询、确认、解决等操作")
public class AlertController {

    private final AlertManagementService alertManagementService;

    public AlertController(AlertManagementService alertManagementService) {
        this.alertManagementService = alertManagementService;
    }

    /**
     * 获取告警列表
     */
    @GetMapping
    @Operation(
        summary = "获取告警列表",
        description = "查询所有告警，支持按状态、订阅、API端点等条件过滤"
    )
    @Parameters(
        {
            @Parameter(
                name = "status",
                description = "告警状态: OPEN, ACKED, RESOLVED",
                example = "OPEN"
            ),
            @Parameter(
                name = "active",
                description = "是否活跃",
                example = "true"
            ),
            @Parameter(
                name = "subscriptionId",
                description = "订阅ID",
                example = "1"
            ),
            @Parameter(
                name = "apiEndpointId",
                description = "API端点ID",
                example = "1"
            ),
        }
    )
    @ApiResponses(
        {
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                responseCode = "200",
                description = "成功返回告警列表",
                content = @Content(
                    schema = @Schema(implementation = AlertResponse.class)
                )
            ),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                responseCode = "500",
                description = "服务器内部错误",
                content = @Content
            ),
        }
    )
    public ApiResponse<List<AlertResponse>> list(
        @RequestParam(required = false) AlertStatus status,
        @RequestParam(required = false) Boolean active,
        @RequestParam(required = false) Long subscriptionId,
        @RequestParam(required = false) Long apiEndpointId
    ) {
        return ApiResponse.ok(
            alertManagementService.listAlerts(
                status,
                active,
                subscriptionId,
                apiEndpointId
            )
        );
    }

    /**
     * 立即评估所有告警
     */
    @PostMapping("/evaluate")
    @Operation(
        summary = "立即评估告警",
        description = "手动触发告警评估，不等待定时任务"
    )
    @ApiResponses(
        {
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                responseCode = "200",
                description = "评估完成"
            ),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                responseCode = "500",
                description = "服务器内部错误",
                content = @Content
            ),
        }
    )
    public ApiResponse<Void> evaluateNow() {
        alertManagementService.evaluateAlertsNow();
        return ApiResponse.ok();
    }

    /**
     * 确认告警
     */
    @PostMapping("/{id}/ack")
    @Operation(
        summary = "确认告警",
        description = "将告警状态更新为已确认（ACKED），表示已收到告警"
    )
    @Parameter(
        name = "id",
        description = "告警ID",
        required = true,
        example = "1"
    )
    @ApiResponses(
        {
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                responseCode = "200",
                description = "成功确认告警"
            ),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                responseCode = "404",
                description = "告警不存在"
            ),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                responseCode = "500",
                description = "服务器内部错误",
                content = @Content
            ),
        }
    )
    public ApiResponse<Void> ack(@PathVariable Long id) {
        alertManagementService.acknowledgeAlert(id);
        return ApiResponse.ok();
    }

    /**
     * 获取告警时间线
     */
    @GetMapping("/timeline")
    @Operation(
        summary = "获取告警时间线",
        description = "获取最近触发和最近通知的告警"
    )
    @Parameters(
        {
            @Parameter(
                name = "status",
                description = "告警状态",
                example = "OPEN"
            ),
            @Parameter(
                name = "active",
                description = "是否活跃",
                example = "true"
            ),
            @Parameter(
                name = "subscriptionId",
                description = "订阅ID",
                example = "1"
            ),
            @Parameter(
                name = "apiEndpointId",
                description = "API端点ID",
                example = "1"
            ),
            @Parameter(
                name = "limit",
                description = "返回结果数量（1-50）",
                example = "10"
            ),
        }
    )
    @ApiResponses(
        {
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                responseCode = "200",
                description = "成功返回告警时间线",
                content = @Content(
                    schema = @Schema(implementation = TimelineResponse.class)
                )
            ),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                responseCode = "400",
                description = "参数错误",
                content = @Content
            ),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                responseCode = "500",
                description = "服务器内部错误",
                content = @Content
            ),
        }
    )
    public ApiResponse<TimelineResponse> timeline(
        @RequestParam(required = false) AlertStatus status,
        @RequestParam(required = false) Boolean active,
        @RequestParam(required = false) Long subscriptionId,
        @RequestParam(required = false) Long apiEndpointId,
        @RequestParam(defaultValue = "10") int limit
    ) {
        return ApiResponse.ok(
            alertManagementService.getTimelineAlerts(
                status,
                active,
                subscriptionId,
                apiEndpointId,
                limit
            )
        );
    }

    /**
     * 解决告警
     */
    @PostMapping("/{id}/resolve")
    @Operation(
        summary = "解决告警",
        description = "将告警状态更新为已解决（RESOLVED），标记为不活跃"
    )
    @Parameter(
        name = "id",
        description = "告警ID",
        required = true,
        example = "1"
    )
    @ApiResponses(
        {
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                responseCode = "200",
                description = "成功解决告警"
            ),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                responseCode = "404",
                description = "告警不存在"
            ),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                responseCode = "500",
                description = "服务器内部错误",
                content = @Content
            ),
        }
    )
    public ApiResponse<Void> resolve(@PathVariable Long id) {
        alertManagementService.resolveAlert(id);
        return ApiResponse.ok();
    }

    /**
     * 告警响应DTO
     */
    @Schema(description = "告警响应")
    public record AlertResponse(
        @Schema(description = "告警 ID", example = "1") Long id,
        @Schema(description = "策略 ID（可为空）", example = "10") Long policyId,
        @NotNull
        @Schema(description = "订阅 ID", example = "1")
        Long subscriptionId,
        @Schema(description = "订阅名称（可为空）", example = "订单服务-生产环境") String subscriptionName,
        @NotNull
        @Schema(description = "API 端点 ID", example = "100")
        Long apiEndpointId,
        @Schema(description = "服务名", example = "order-service") String serviceName,
        @Schema(description = "环境名", example = "prod") String environment,
        @Schema(description = "HTTP 方法", example = "GET") String httpMethod,
        @Schema(description = "路由", example = "/api/orders") String route,
        @Schema(description = "策略模板类型（字符串）", example = "ERROR_RATE_SPIKE") String templateType,
        @Schema(description = "告警状态", example = "OPEN") AlertStatus status,
        @Schema(description = "是否活跃（未解决）", example = "true") boolean active,
        @Schema(description = "告警标题", example = "[order-service] 错误率突增") String title,
        @Schema(description = "告警详情（文本）") String details,
        @Schema(description = "告警详情（JSON，解析后的结构，可为空）") Map<String, Object> detailsJson,
        @Schema(description = "首次触发时间") Instant firstTriggeredAt,
        @Schema(description = "最近一次触发时间") Instant lastTriggeredAt,
        @Schema(description = "触发次数", example = "3") long triggerCount,
        @Schema(description = "最近一次通知时间（可为空）") Instant lastNotifiedAt,
        @Schema(description = "确认时间（可为空）") Instant ackedAt,
        @Schema(description = "解决时间（可为空）") Instant resolvedAt
    ) {}

    /**
     * 告警时间线响应DTO
     */
    @Schema(description = "告警时间线响应")
    public record TimelineResponse(
        @Schema(description = "最近触发的告警") List<AlertResponse> triggered,
        @Schema(description = "最近通知的告警") List<AlertResponse> notified
    ) {}
}
