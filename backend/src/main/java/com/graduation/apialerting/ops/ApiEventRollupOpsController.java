package com.graduation.apialerting.ops;

import com.graduation.apialerting.common.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/ops/api-event-rollup")
@Tag(name = "运维", description = "Ops：运行状态、数据保留/清理、rollup 状态等")
public class ApiEventRollupOpsController {

    private final ApiEventRollupOpsService rollupOpsService;

    public ApiEventRollupOpsController(ApiEventRollupOpsService rollupOpsService) {
        this.rollupOpsService = rollupOpsService;
    }

    @GetMapping("/status")
    @Operation(summary = "Rollup 状态", description = "返回 api_event rollup 聚合任务的运行状态与覆盖率信息。")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "成功"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = "服务器内部错误", content = @Content)
    })
    public ApiResponse<ApiEventRollupStatus> status() {
        return ApiResponse.ok(rollupOpsService.getStatus());
    }
}
