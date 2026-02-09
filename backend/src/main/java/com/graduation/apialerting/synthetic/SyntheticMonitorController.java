package com.graduation.apialerting.synthetic;

import com.graduation.apialerting.alert.AlertEngineService;
import com.graduation.apialerting.common.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/synthetic-monitor")
@Tag(name = "合成探测", description = "Synthetic Monitoring：按环境/服务对 API 进行探测，并可选择触发告警评估")
public class SyntheticMonitorController {

    private final SyntheticMonitorService syntheticMonitorService;
    private final AlertEngineService alertEngineService;

    public SyntheticMonitorController(
            SyntheticMonitorService syntheticMonitorService,
            AlertEngineService alertEngineService
    ) {
        this.syntheticMonitorService = syntheticMonitorService;
        this.alertEngineService = alertEngineService;
    }

    @GetMapping("/status")
    @Operation(summary = "探测状态", description = "返回合成探测服务的运行状态（最近一次执行、并发/限速等）。")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "成功"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = "服务器内部错误", content = @Content)
    })
    public ApiResponse<SyntheticMonitorStatus> status() {
        return ApiResponse.ok(syntheticMonitorService.getStatus());
    }

    @PostMapping("/probe-now")
    @Operation(
            summary = "立即探测一次",
            description = "立即对指定 service/environment 范围内的 API 做一次探测。evaluate=true 时会在探测后触发一次告警引擎全量评估。"
    )
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "成功"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = "服务器内部错误", content = @Content)
    })
    public ApiResponse<SyntheticMonitorService.ProbeRunResult> probeNow(
            @RequestParam(required = false)
            @Parameter(name = "serviceName", description = "服务名称（可选）", example = "user-service")
            String serviceName,
            @RequestParam(required = false)
            @Parameter(name = "environment", description = "环境名称（可选）", example = "prod")
            String environment,
            @RequestParam(defaultValue = "false")
            @Parameter(name = "evaluate", description = "探测后是否触发一次告警评估", example = "false")
            boolean evaluate,
            @RequestBody(required = false)
            @Schema(description = "可选：本次探测的临时覆盖配置（headers/body/允许方法等）")
            SyntheticMonitorService.ProbeRequestConfig requestConfig
    ) {
        SyntheticMonitorService.ProbeRunResult result = syntheticMonitorService.probeNow(serviceName, environment, requestConfig);
        if (evaluate) {
            alertEngineService.evaluateAll();
        }
        return ApiResponse.ok(result);
    }
}
