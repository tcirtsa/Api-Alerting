package com.graduation.apialerting.ops;

import com.graduation.apialerting.common.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/ops/api-event-retention")
@Tag(name = "运维", description = "Ops：运行状态、数据保留/清理、rollup 状态等")
public class ApiEventRetentionController {

    private final ApiEventRetentionService retentionService;

    public ApiEventRetentionController(ApiEventRetentionService retentionService) {
        this.retentionService = retentionService;
    }

    @GetMapping("/status")
    @Operation(summary = "Retention 状态", description = "返回 api_event 数据保留/清理任务的配置与当前统计信息。")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "成功"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = "服务器内部错误", content = @Content)
    })
    public ApiResponse<ApiEventRetentionService.RetentionStatus> status() {
        return ApiResponse.ok(retentionService.getStatus());
    }

    @PostMapping("/cleanup")
    @Operation(summary = "手动执行清理", description = "手动执行一次 api_event 清理任务。dryRun=true 表示演练（只计算不删除）。")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "成功"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = "服务器内部错误", content = @Content)
    })
    public ApiResponse<ApiEventRetentionService.CleanupResult> cleanup(
            @RequestParam(defaultValue = "false")
            @Parameter(name = "dryRun", description = "是否演练（不实际删除）", example = "false")
            boolean dryRun
    ) {
        return ApiResponse.ok(retentionService.cleanupOnce(dryRun));
    }
}
