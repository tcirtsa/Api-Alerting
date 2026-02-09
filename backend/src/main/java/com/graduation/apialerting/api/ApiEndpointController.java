package com.graduation.apialerting.api;

import com.graduation.apialerting.common.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.Parameters;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * API端点管理接口
 */
@RestController
@RequestMapping("/api/v1/apis")
@Tag(name = "API端点管理", description = "API端点的查询、忽略等操作")
public class ApiEndpointController {

    private final ApiEndpointService service;

    public ApiEndpointController(ApiEndpointService service) {
        this.service = service;
    }

    /**
     * 获取API端点列表
     */
    @GetMapping
    @Operation(
        summary = "获取API端点列表",
        description = "查询所有已发现的API端点，支持按服务、环境、HTTP方法过滤"
    )
    @Parameters(
        {
            @Parameter(
                name = "serviceName",
                description = "服务名称，模糊匹配",
                example = "user-service"
            ),
            @Parameter(
                name = "environment",
                description = "环境名称",
                example = "prod"
            ),
            @Parameter(
                name = "httpMethod",
                description = "HTTP方法",
                example = "GET"
            ),
            @Parameter(
                name = "includeIgnored",
                description = "是否包含已忽略的端点",
                example = "true"
            ),
        }
    )
    @ApiResponses(
        {
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                responseCode = "200",
                description = "成功返回API端点列表",
                content = @Content(
                    schema = @Schema(implementation = ApiEndpointResponse.class)
                )
            ),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                responseCode = "500",
                description = "服务器内部错误",
                content = @Content
            ),
        }
    )
    public ApiResponse<List<ApiEndpointResponse>> list(
        @RequestParam(required = false) String serviceName,
        @RequestParam(required = false) String environment,
        @RequestParam(required = false) String httpMethod,
        @RequestParam(defaultValue = "true") boolean includeIgnored
    ) {
        return ApiResponse.ok(
            service.listApis(
                serviceName,
                environment,
                httpMethod,
                includeIgnored
            )
        );
    }

    /**
     * 标记API端点为已忽略
     */
    @PostMapping("/{id}/ignore")
    @Operation(
        summary = "忽略API端点",
        description = "将指定ID的API端点标记为已忽略，将不再产生告警"
    )
    @Parameter(
        name = "id",
        description = "API端点ID",
        required = true,
        example = "1"
    )
    @ApiResponses(
        {
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                responseCode = "200",
                description = "成功忽略API端点"
            ),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                responseCode = "404",
                description = "API端点不存在"
            ),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                responseCode = "500",
                description = "服务器内部错误",
                content = @Content
            ),
        }
    )
    public ApiResponse<Void> ignore(@PathVariable Long id) {
        service.ignoreApi(id);
        return ApiResponse.ok();
    }

    /**
     * 取消忽略API端点
     */
    @PostMapping("/{id}/unignore")
    @Operation(
        summary = "取消忽略API端点",
        description = "将指定ID的API端点恢复为非忽略状态，重新开始监控"
    )
    @Parameter(
        name = "id",
        description = "API端点ID",
        required = true,
        example = "1"
    )
    @ApiResponses(
        {
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                responseCode = "200",
                description = "成功取消忽略API端点"
            ),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                responseCode = "404",
                description = "API端点不存在"
            ),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                responseCode = "500",
                description = "服务器内部错误",
                content = @Content
            ),
        }
    )
    public ApiResponse<Void> unignore(@PathVariable Long id) {
        service.unignoreApi(id);
        return ApiResponse.ok();
    }
}
