package com.graduation.apialerting.policy;

import com.graduation.apialerting.common.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Arrays;
import java.util.List;

@RestController
@RequestMapping("/api/v1/policy-templates")
@Tag(name = "策略", description = "策略模板：内置的告警策略类型与默认参数说明")
public class PolicyTemplateController {

    @GetMapping
    @Operation(summary = "模板列表", description = "返回系统内置的策略模板（含默认参数、触发条件与调参建议）。")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "成功"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = "服务器内部错误", content = @Content)
    })
    public ApiResponse<List<PolicyTemplateResponse>> list() {
        List<PolicyTemplateResponse> data = Arrays.stream(PolicyTemplateType.values())
                .map(PolicyTemplateResponse::fromType)
                .toList();
        return ApiResponse.ok(data);
    }

    @Schema(description = "策略模板响应")
    public record PolicyTemplateResponse(
            @Schema(description = "模板类型（枚举名）", example = "ERROR_RATE_SPIKE") String type,
            @Schema(description = "展示名称", example = "错误率突增") String displayName,
            @Schema(description = "默认倍率", example = "3.0") double defaultMultiplier,
            @Schema(description = "默认最小样本量", example = "20") int defaultMinSampleCount,
            @Schema(description = "默认冷却时间（秒）", example = "300") int defaultCooldownSeconds,
            @Schema(description = "模板说明") String description,
            @Schema(description = "触发条件说明", example = "当前窗口错误率 > 基线窗口错误率 * multiplier") String triggerCondition,
            @Schema(description = "调参建议") String tuningTips
    ) {
        public static PolicyTemplateResponse fromType(PolicyTemplateType type) {
            return new PolicyTemplateResponse(
                    type.name(),
                    type.getDisplayName(),
                    type.getDefaultMultiplier(),
                    type.getDefaultMinSampleCount(),
                    type.getDefaultCooldownSeconds(),
                    type.getDescription(),
                    type.getTriggerCondition(),
                    type.getTuningTips()
            );
        }
    }
}
