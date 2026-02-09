package com.graduation.apialerting.ingest;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "事件上报处理结果")
public record IngestEventResult(
        @Schema(description = "是否写入成功", example = "true") boolean stored,
        @Schema(description = "是否被全局忽略规则过滤", example = "false") boolean ignoredByGlobalRule,
        @Schema(description = "关联的 API 端点 ID（可为空）", example = "1") Long apiEndpointId
) {
}
