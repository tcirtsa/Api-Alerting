package com.graduation.apialerting.ingest;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.Instant;

@Schema(description = "外部 API 调用事件上报请求")
public record IngestEventRequest(
        @NotBlank @Size(max = 128)
        @Schema(description = "服务名称", example = "order-service")
        String serviceName,
        @NotBlank @Size(max = 64)
        @Schema(description = "环境名称", example = "prod")
        String environment,
        @NotBlank @Size(max = 16)
        @Schema(description = "HTTP 方法", example = "GET")
        String httpMethod,
        @NotBlank @Size(max = 512)
        @Schema(description = "API 路由（建议为模板化 route，如 /api/users/{id}）", example = "/api/orders/{id}")
        String route,
        @Schema(description = "HTTP 状态码（可为空，空表示未知）", example = "200")
        Integer statusCode,
        @Schema(description = "延迟（毫秒，可为空）", example = "23")
        Long latencyMs,
        @Size(max = 2048)
        @Schema(description = "错误信息（可为空）", example = "timeout")
        String errorMessage,
        @Schema(description = "事件发生时间（可为空，为空则使用服务器接收时间）")
        Instant occurredAt
) {
}
