package com.graduation.apialerting.api;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

@Schema(description = "API 端点响应")
public record ApiEndpointResponse(
        @Schema(description = "API 端点 ID", example = "1") Long id,
        @Schema(description = "服务名", example = "order-service") String serviceName,
        @Schema(description = "环境名", example = "prod") String environment,
        @Schema(description = "HTTP 方法", example = "GET") String httpMethod,
        @Schema(description = "路由", example = "/api/orders") String route,
        @Schema(description = "是否已忽略", example = "false") boolean ignored,
        @Schema(description = "样本量（已观测到的请求次数/统计数）", example = "120") long sampleCount,
        @Schema(description = "最近一次观测时间（可为空）") Instant lastSeenAt
) {
    public static ApiEndpointResponse fromEntity(ApiEndpointEntity entity) {
        return new ApiEndpointResponse(
                entity.getId(),
                entity.getServiceName(),
                entity.getEnvironment(),
                entity.getHttpMethod(),
                entity.getRoute(),
                entity.isIgnored(),
                entity.getSampleCount(),
                entity.getLastSeenAt()
        );
    }
}
