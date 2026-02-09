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
@RequestMapping("/api/v1/ops/alert-engine")
@Tag(name = "运维", description = "Ops：运行状态、数据保留/清理、rollup 状态等")
public class AlertEngineOpsController {

    private final AlertEngineOpsService opsService;

    public AlertEngineOpsController(AlertEngineOpsService opsService) {
        this.opsService = opsService;
    }

    @GetMapping("/status")
    @Operation(summary = "告警引擎状态", description = "返回告警引擎调度周期、窗口参数等运行状态信息。")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "成功"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = "服务器内部错误", content = @Content)
    })
    public ApiResponse<AlertEngineStatus> status() {
        return ApiResponse.ok(opsService.getStatus());
    }
}
