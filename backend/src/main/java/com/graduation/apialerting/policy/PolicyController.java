package com.graduation.apialerting.policy;

import com.graduation.apialerting.common.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

import static org.springframework.http.HttpStatus.NOT_FOUND;

@RestController
@RequestMapping("/api/v1/policies")
@Tag(name = "策略", description = "自动策略：订阅创建后自动生成，可调参以控制告警敏感度/噪声")
public class PolicyController {

    private final PolicyRepository policyRepository;

    public PolicyController(PolicyRepository policyRepository) {
        this.policyRepository = policyRepository;
    }

    @GetMapping
    @Operation(summary = "策略列表", description = "按 subscriptionId 查询策略列表（订阅创建/更新后会自动生成）。")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "成功"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "参数错误", content = @Content),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = "服务器内部错误", content = @Content)
    })
    public ApiResponse<List<PolicyResponse>> list(
            @RequestParam
            @NotNull
            @Parameter(name = "subscriptionId", description = "订阅 ID", required = true, example = "1")
            Long subscriptionId
    ) {
        List<PolicyResponse> data = policyRepository.findBySubscriptionId(subscriptionId)
                .stream()
                .map(PolicyResponse::fromEntity)
                .toList();
        return ApiResponse.ok(data);
    }

    @PostMapping("/{id}/tune")
    @Operation(summary = "调参策略", description = "更新 multiplier/minSampleCount/cooldown 及可选窗口参数。留空/为 0 的窗口参数会回退到系统默认值。")
    @Parameter(name = "id", description = "策略 ID", required = true, example = "1")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "成功"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "参数错误", content = @Content),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "策略不存在", content = @Content),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = "服务器内部错误", content = @Content)
    })
    public ApiResponse<PolicyResponse> tune(@PathVariable Long id, @Valid @RequestBody TunePolicyRequest request) {
        PolicyEntity entity = policyRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Policy not found"));

        if (request.multiplier() != null) {
            entity.setMultiplier(request.multiplier());
        }
        if (request.minSampleCount() != null) {
            entity.setMinSampleCount(request.minSampleCount());
        }
        if (request.cooldownSeconds() != null) {
            entity.setCooldownSeconds(request.cooldownSeconds());
        }
        if (request.currentWindowSeconds() != null) {
            entity.setCurrentWindowSeconds(request.currentWindowSeconds() > 0 ? request.currentWindowSeconds() : null);
        }
        if (request.baselineWindowSeconds() != null) {
            entity.setBaselineWindowSeconds(request.baselineWindowSeconds() > 0 ? request.baselineWindowSeconds() : null);
        }
        if (request.noTrafficWindowSeconds() != null) {
            entity.setNoTrafficWindowSeconds(request.noTrafficWindowSeconds() > 0 ? request.noTrafficWindowSeconds() : null);
        }

        return ApiResponse.ok(PolicyResponse.fromEntity(policyRepository.save(entity)));
    }

    @PostMapping("/{id}/enable")
    @Operation(summary = "启用策略", description = "启用策略后，告警引擎会将其纳入评估。")
    @Parameter(name = "id", description = "策略 ID", required = true, example = "1")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "成功"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "策略不存在", content = @Content),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = "服务器内部错误", content = @Content)
    })
    public ApiResponse<Void> enable(@PathVariable Long id) {
        PolicyEntity entity = policyRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Policy not found"));
        entity.setEnabled(true);
        policyRepository.save(entity);
        return ApiResponse.ok();
    }

    @PostMapping("/{id}/disable")
    @Operation(summary = "停用策略", description = "停用策略后，告警引擎将忽略该策略的评估与告警生成。")
    @Parameter(name = "id", description = "策略 ID", required = true, example = "1")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "成功"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "策略不存在", content = @Content),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = "服务器内部错误", content = @Content)
    })
    public ApiResponse<Void> disable(@PathVariable Long id) {
        PolicyEntity entity = policyRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Policy not found"));
        entity.setEnabled(false);
        policyRepository.save(entity);
        return ApiResponse.ok();
    }

    @Schema(description = "策略调参请求（部分更新：字段可为空）")
    public record TunePolicyRequest(
            @Schema(description = "倍率：越大越不敏感（更不易触发）", example = "3.0")
            Double multiplier,
            @Min(1)
            @Schema(description = "最小样本量：低于该值不触发（避免噪声）", example = "20")
            Integer minSampleCount,
            @Min(0)
            @Schema(description = "冷却时间（秒）：触发后多少秒内不再重复触发", example = "300")
            Integer cooldownSeconds,
            @Min(0)
            @Schema(description = "当前窗口（秒）：为 0 或空表示使用系统默认值", example = "300")
            Integer currentWindowSeconds,
            @Min(0)
            @Schema(description = "基线窗口（秒）：为 0 或空表示使用系统默认值", example = "3600")
            Integer baselineWindowSeconds,
            @Min(0)
            @Schema(description = "无流量窗口（秒）：为 0 或空表示使用系统默认值", example = "600")
            Integer noTrafficWindowSeconds
    ) {
    }

    @Schema(description = "策略响应")
    public record PolicyResponse(
            @Schema(description = "策略 ID", example = "1") Long id,
            @Schema(description = "订阅 ID", example = "1") Long subscriptionId,
            @Schema(description = "API 端点 ID", example = "100") Long apiEndpointId,
            @Schema(description = "策略模板类型（字符串）", example = "ERROR_RATE_SPIKE") String templateType,
            @Schema(description = "是否启用", example = "false") boolean enabled,
            @Schema(description = "倍率", example = "3.0") double multiplier,
            @Schema(description = "最小样本量", example = "20") int minSampleCount,
            @Schema(description = "冷却时间（秒）", example = "300") int cooldownSeconds,
            @Schema(description = "当前窗口（秒，可为空）", example = "300") Integer currentWindowSeconds,
            @Schema(description = "基线窗口（秒，可为空）", example = "3600") Integer baselineWindowSeconds,
            @Schema(description = "无流量窗口（秒，可为空）", example = "600") Integer noTrafficWindowSeconds
    ) {
        public static PolicyResponse fromEntity(PolicyEntity entity) {
            return new PolicyResponse(
                    entity.getId(),
                    entity.getSubscriptionId(),
                    entity.getApiEndpointId(),
                    entity.getTemplateType().name(),
                    entity.isEnabled(),
                    entity.getMultiplier(),
                    entity.getMinSampleCount(),
                    entity.getCooldownSeconds(),
                    entity.getCurrentWindowSeconds(),
                    entity.getBaselineWindowSeconds(),
                    entity.getNoTrafficWindowSeconds()
            );
        }
    }
}
