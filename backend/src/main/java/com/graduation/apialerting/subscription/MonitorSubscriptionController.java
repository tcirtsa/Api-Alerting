package com.graduation.apialerting.subscription;

import com.graduation.apialerting.alert.AlertRepository;
import com.graduation.apialerting.api.ApiEndpointEntity;
import com.graduation.apialerting.api.ApiEndpointRepository;
import com.graduation.apialerting.api.ApiEndpointResponse;
import com.graduation.apialerting.common.ApiResponse;
import com.graduation.apialerting.ignore.MatchType;
import com.graduation.apialerting.policy.PolicyGeneratorService;
import com.graduation.apialerting.policy.PolicyRepository;
import com.graduation.apialerting.policy.PolicyTemplateType;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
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
import java.util.Arrays;
import java.util.List;

import static org.springframework.http.HttpStatus.NOT_FOUND;

@RestController
@RequestMapping("/api/v1/monitor-subscriptions")
@Tag(name = "订阅", description = "监控订阅：定义监控范围，系统据此自动生成策略与告警")
public class MonitorSubscriptionController {

    private final MonitorSubscriptionRepository subscriptionRepository;
    private final ApiEndpointRepository apiEndpointRepository;
    private final PolicyGeneratorService policyGeneratorService;
    private final PolicyRepository policyRepository;
    private final AlertRepository alertRepository;

    public MonitorSubscriptionController(
            MonitorSubscriptionRepository subscriptionRepository,
            ApiEndpointRepository apiEndpointRepository,
            PolicyGeneratorService policyGeneratorService,
            PolicyRepository policyRepository,
            AlertRepository alertRepository
    ) {
        this.subscriptionRepository = subscriptionRepository;
        this.apiEndpointRepository = apiEndpointRepository;
        this.policyGeneratorService = policyGeneratorService;
        this.policyRepository = policyRepository;
        this.alertRepository = alertRepository;
    }

    @GetMapping
    @Operation(summary = "订阅列表", description = "返回当前所有监控订阅（按 id 倒序），用于前端列表展示与后续选择。")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "成功"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = "服务器内部错误", content = @Content)
    })
    public ApiResponse<List<MonitorSubscriptionResponse>> list() {
        List<MonitorSubscriptionResponse> data = subscriptionRepository.findAll(Sort.by(Sort.Direction.DESC, "id"))
                .stream()
                .map(MonitorSubscriptionResponse::fromEntity)
                .toList();
        return ApiResponse.ok(data);
    }

    @PostMapping("/preview")
    @Operation(
            summary = "预览订阅匹配范围",
            description = "在创建订阅前进行预览：根据 service/environment/routePattern/matchType 计算可匹配的 API 数量，并返回部分样例。"
    )
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "成功"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "参数错误", content = @Content),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = "服务器内部错误", content = @Content)
    })
    public ApiResponse<MonitorSubscriptionPreviewResponse> preview(@Valid @RequestBody PreviewSubscriptionRequest request) {
        PreviewResult previewResult = computePreview(request.serviceName(), request.environment(), request.routePattern(), request.matchType());

        MonitorSubscriptionPreviewResponse data = new MonitorSubscriptionPreviewResponse(
                previewResult.matchedApis.size(),
                previewResult.matchedApis.stream().limit(20).map(ApiEndpointResponse::fromEntity).toList(),
                Arrays.stream(PolicyTemplateType.values()).map(Enum::name).toList()
        );
        return ApiResponse.ok(data);
    }

    @PostMapping
    @Operation(summary = "创建订阅", description = "创建监控订阅，并自动生成默认策略（policies）。")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "成功"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "参数错误", content = @Content),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = "服务器内部错误", content = @Content)
    })
    public ApiResponse<MonitorSubscriptionResponse> create(@Valid @RequestBody CreateSubscriptionRequest request) {
        MonitorSubscriptionEntity entity = new MonitorSubscriptionEntity();
        entity.setName(request.name());
        entity.setServiceName(request.serviceName());
        entity.setEnvironment(request.environment());
        entity.setRoutePattern(request.routePattern());
        entity.setMatchType(request.matchType());
        entity.setEnabled(true);

        MonitorSubscriptionEntity saved = subscriptionRepository.save(entity);
        policyGeneratorService.generateDefaultsForSubscription(saved.getId());

        return ApiResponse.ok(MonitorSubscriptionResponse.fromEntity(saved));
    }

    @PutMapping("/{id}")
    @Operation(summary = "更新订阅", description = "更新订阅名称、路由匹配范围等，并重新生成默认策略。")
    @Parameter(name = "id", description = "订阅 ID", required = true, example = "1")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "成功"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "参数错误", content = @Content),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "订阅不存在", content = @Content),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = "服务器内部错误", content = @Content)
    })
    public ApiResponse<MonitorSubscriptionResponse> update(@PathVariable Long id, @Valid @RequestBody UpdateSubscriptionRequest request) {
        MonitorSubscriptionEntity entity = subscriptionRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Subscription not found"));

        entity.setName(request.name());
        entity.setRoutePattern(request.routePattern());
        entity.setMatchType(request.matchType());
        MonitorSubscriptionEntity saved = subscriptionRepository.save(entity);

        policyGeneratorService.generateDefaultsForSubscription(saved.getId());
        return ApiResponse.ok(MonitorSubscriptionResponse.fromEntity(saved));
    }

    @PostMapping("/{id}/enable")
    @Operation(summary = "启用订阅", description = "启用订阅后将恢复策略生成与告警评估。")
    @Parameter(name = "id", description = "订阅 ID", required = true, example = "1")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "成功"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "订阅不存在", content = @Content),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = "服务器内部错误", content = @Content)
    })
    public ApiResponse<Void> enable(@PathVariable Long id) {
        MonitorSubscriptionEntity entity = subscriptionRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Subscription not found"));
        entity.setEnabled(true);
        subscriptionRepository.save(entity);
        policyGeneratorService.generateDefaultsForSubscription(entity.getId());
        return ApiResponse.ok();
    }

    @PostMapping("/{id}/disable")
    @Operation(summary = "停用订阅", description = "停用订阅后将停止该订阅范围内的策略/告警工作流。")
    @Parameter(name = "id", description = "订阅 ID", required = true, example = "1")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "成功"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "订阅不存在", content = @Content),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = "服务器内部错误", content = @Content)
    })
    public ApiResponse<Void> disable(@PathVariable Long id) {
        MonitorSubscriptionEntity entity = subscriptionRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Subscription not found"));
        entity.setEnabled(false);
        subscriptionRepository.save(entity);
        return ApiResponse.ok();
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "删除订阅", description = "删除订阅，并清理该订阅下的策略与告警数据。")
    @Parameter(name = "id", description = "订阅 ID", required = true, example = "1")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "成功"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "订阅不存在", content = @Content),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = "服务器内部错误", content = @Content)
    })
    public ApiResponse<Void> delete(@PathVariable Long id) {
        MonitorSubscriptionEntity entity = subscriptionRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Subscription not found"));
        policyRepository.deleteBySubscriptionId(id);
        alertRepository.deleteBySubscriptionId(id);
        subscriptionRepository.delete(entity);
        return ApiResponse.ok();
    }

    @PostMapping("/{id}/snooze")
    @Operation(summary = "订阅静默", description = "将订阅静默一段时间（默认 60 分钟），静默期内可用于抑制告警。")
    @Parameter(name = "id", description = "订阅 ID", required = true, example = "1")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "成功"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "参数错误", content = @Content),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "订阅不存在", content = @Content),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = "服务器内部错误", content = @Content)
    })
    public ApiResponse<Void> snooze(@PathVariable Long id, @Valid @RequestBody SnoozeRequest request) {
        MonitorSubscriptionEntity entity = subscriptionRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Subscription not found"));

        int minutes = request.minutes() == null ? 60 : request.minutes();
        entity.setSnoozedUntil(Instant.now().plusSeconds(minutes * 60L));
        subscriptionRepository.save(entity);
        return ApiResponse.ok();
    }

    @PostMapping("/{id}/unsnooze")
    @Operation(summary = "取消静默", description = "取消订阅静默状态，立即恢复正常告警评估。")
    @Parameter(name = "id", description = "订阅 ID", required = true, example = "1")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "成功"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "订阅不存在", content = @Content),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = "服务器内部错误", content = @Content)
    })
    public ApiResponse<Void> unsnooze(@PathVariable Long id) {
        MonitorSubscriptionEntity entity = subscriptionRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Subscription not found"));
        entity.setSnoozedUntil(null);
        subscriptionRepository.save(entity);
        return ApiResponse.ok();
    }

    private PreviewResult computePreview(String serviceName, String environment, String routePattern, MatchType matchType) {
        MonitorSubscriptionEntity probe = new MonitorSubscriptionEntity();
        probe.setServiceName(serviceName);
        probe.setEnvironment(environment);
        probe.setRoutePattern(routePattern);
        probe.setMatchType(matchType);

        List<ApiEndpointEntity> endpoints = apiEndpointRepository.findByServiceNameAndEnvironment(serviceName, environment);
        List<ApiEndpointEntity> matched = endpoints.stream()
                .filter(e -> !e.isIgnored())
                .filter(e -> probe.matchesRoute(e.getRoute()))
                .toList();

        return new PreviewResult(matched);
    }

    private record PreviewResult(List<ApiEndpointEntity> matchedApis) {
    }

    @Schema(description = "订阅预览请求：用于计算该订阅会匹配到哪些 API")
    public record PreviewSubscriptionRequest(
            @NotBlank @Size(max = 128)
            @Schema(description = "服务名（Service）", example = "order-service")
            String serviceName,
            @NotBlank @Size(max = 64)
            @Schema(description = "环境名（Environment）", example = "prod")
            String environment,
            @Size(max = 512)
            @Schema(description = "路由模式（可为空：表示匹配全部）", example = "/api/orders")
            String routePattern,
            @NotNull
            @Schema(description = "匹配类型：EXACT=精确；PREFIX=前缀；REGEX=正则", example = "PREFIX")
            MatchType matchType
    ) {
    }

    @Schema(description = "创建订阅请求")
    public record CreateSubscriptionRequest(
            @NotBlank @Size(max = 128)
            @Schema(description = "订阅名称", example = "订单服务-生产环境")
            String name,
            @NotBlank @Size(max = 128)
            @Schema(description = "服务名（Service）", example = "order-service")
            String serviceName,
            @NotBlank @Size(max = 64)
            @Schema(description = "环境名（Environment）", example = "prod")
            String environment,
            @Size(max = 512)
            @Schema(description = "路由模式（可为空：表示匹配全部）", example = "/api/")
            String routePattern,
            @NotNull
            @Schema(description = "匹配类型：EXACT/PREFIX/REGEX", example = "PREFIX")
            MatchType matchType
    ) {
    }

    @Schema(description = "更新订阅请求")
    public record UpdateSubscriptionRequest(
            @NotBlank @Size(max = 128)
            @Schema(description = "订阅名称", example = "订单服务-生产环境(核心接口)")
            String name,
            @Size(max = 512)
            @Schema(description = "路由模式（可为空：表示匹配全部）", example = "/api/orders")
            String routePattern,
            @NotNull
            @Schema(description = "匹配类型：EXACT/PREFIX/REGEX", example = "EXACT")
            MatchType matchType
    ) {
    }

    @Schema(description = "订阅静默请求")
    public record SnoozeRequest(
            @Min(1) @Max(10080)
            @Schema(description = "静默分钟数：1~10080（最多 7 天）；为空则默认 60", example = "60")
            Integer minutes
    ) {
    }

    @Schema(description = "订阅响应")
    public record MonitorSubscriptionResponse(
            @Schema(description = "订阅 ID", example = "1") Long id,
            @Schema(description = "订阅名称", example = "订单服务-生产环境") String name,
            @Schema(description = "服务名", example = "order-service") String serviceName,
            @Schema(description = "环境名", example = "prod") String environment,
            @Schema(description = "路由模式（可为空）", example = "/api/") String routePattern,
            @Schema(description = "匹配类型（字符串）", example = "PREFIX") String matchType,
            @Schema(description = "是否启用", example = "true") boolean enabled,
            @Schema(description = "静默截止时间（可为空）", example = "2026-02-08T16:00:00Z") Instant snoozedUntil
    ) {
        public static MonitorSubscriptionResponse fromEntity(MonitorSubscriptionEntity entity) {
            return new MonitorSubscriptionResponse(
                    entity.getId(),
                    entity.getName(),
                    entity.getServiceName(),
                    entity.getEnvironment(),
                    entity.getRoutePattern(),
                    entity.getMatchType().name(),
                    entity.isEnabled(),
                    entity.getSnoozedUntil()
            );
        }
    }

    @Schema(description = "订阅预览响应")
    public record MonitorSubscriptionPreviewResponse(
            @Schema(description = "命中 API 数量", example = "12") long matchedApiCount,
            @Schema(description = "命中的 API 样例（最多 20 条）") List<ApiEndpointResponse> matchedApis,
            @Schema(description = "可用/推荐的策略模板类型", example = "[\"ERROR_RATE_SPIKE\",\"LATENCY_SPIKE\"]") List<String> recommendedPolicyTemplates
    ) {
    }
}
