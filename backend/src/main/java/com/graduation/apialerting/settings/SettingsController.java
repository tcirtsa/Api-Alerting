package com.graduation.apialerting.settings;

import com.graduation.apialerting.common.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import static com.graduation.apialerting.settings.SettingsModels.*;

@RestController
@RequestMapping("/api/v1/settings")
@Tag(name = "设置中心", description = "系统全局运行参数：告警引擎、合成探测、Retention/Rollup、自定义 CSS")
public class SettingsController {

    private final SettingsService settingsService;

    public SettingsController(SettingsService settingsService) {
        this.settingsService = settingsService;
    }

    @GetMapping
    @Operation(summary = "获取全量设置快照", description = "返回当前系统的完整配置快照，前端用于初始化设置中心页面。")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "成功"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = "服务器内部错误", content = @Content)
    })
    public ApiResponse<SettingsSnapshot> snapshot() {
        return ApiResponse.ok(settingsService.getSnapshot());
    }

    @PostMapping("/alert-engine")
    @Operation(summary = "更新告警引擎设置", description = "更新告警评估窗口与调度参数。字段为部分更新（未提供的字段保持不变）。")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "成功"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "参数错误", content = @Content),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = "服务器内部错误", content = @Content)
    })
    public ApiResponse<SettingsSnapshot> updateAlertEngine(@Valid @RequestBody AlertEngineSettingsRequest request) {
        return ApiResponse.ok(settingsService.updateAlertEngineSettings(request));
    }

    @PostMapping("/synthetic-monitor")
    @Operation(summary = "更新合成探测设置", description = "更新合成探测的定时调度、并发/限速、超时、默认 headers/body 等配置。字段为部分更新。")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "成功"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "参数错误", content = @Content),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = "服务器内部错误", content = @Content)
    })
    public ApiResponse<SettingsSnapshot> updateSyntheticMonitor(@Valid @RequestBody SyntheticMonitorSettingsRequest request) {
        return ApiResponse.ok(settingsService.updateSyntheticMonitorSettings(request));
    }

    @PostMapping("/api-event-retention")
    @Operation(summary = "更新 Retention 设置", description = "更新 api_event 数据保留/清理参数（如 keepDays、fixedDelayMs、batchSize）。字段为部分更新。")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "成功"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "参数错误", content = @Content),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = "服务器内部错误", content = @Content)
    })
    public ApiResponse<SettingsSnapshot> updateRetention(@Valid @RequestBody ApiEventRetentionSettingsRequest request) {
        return ApiResponse.ok(settingsService.updateRetentionSettings(request));
    }

    @PostMapping("/api-event-rollup")
    @Operation(summary = "更新 Rollup 设置", description = "更新 api_event rollup 聚合参数（分钟/小时桶）。字段为部分更新。")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "成功"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "参数错误", content = @Content),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = "服务器内部错误", content = @Content)
    })
    public ApiResponse<SettingsSnapshot> updateRollup(@Valid @RequestBody ApiEventRollupSettingsRequest request) {
        return ApiResponse.ok(settingsService.updateRollupSettings(request));
    }

    @PostMapping("/custom-css")
    @Operation(summary = "更新自定义 CSS", description = "设置全局自定义 CSS（前端会通过事件机制立即生效）。")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "成功"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = "服务器内部错误", content = @Content)
    })
    public ApiResponse<SettingsSnapshot> updateCustomCss(@RequestBody CustomCssRequest request) {
        return ApiResponse.ok(settingsService.updateCustomCss(request));
    }
}
