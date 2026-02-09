package com.graduation.apialerting.notification;

import com.graduation.apialerting.common.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.NotNull;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;

import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.NOT_FOUND;

@RestController
@RequestMapping("/api/v1/notification-dlq")
@Tag(name = "通知", description = "通知 DLQ：发送失败的通知落入 DLQ，可重试/标记已解决")
public class NotificationDlqController {

    private final NotificationDlqRepository repository;
    private final NotificationDispatcherService dispatcherService;

    public NotificationDlqController(
            NotificationDlqRepository repository,
            NotificationDispatcherService dispatcherService
    ) {
        this.repository = repository;
        this.dispatcherService = dispatcherService;
    }

    @GetMapping
    @Operation(summary = "DLQ 列表", description = "查询通知 DLQ 条目，支持按 resolved 过滤，并限制返回条数。")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "成功"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = "服务器内部错误", content = @Content)
    })
    public ApiResponse<List<NotificationDlqResponse>> list(
            @RequestParam(required = false)
            @Parameter(name = "resolved", description = "是否已解决（可选）", example = "false")
            Boolean resolved,
            @RequestParam(defaultValue = "200")
            @Parameter(name = "limit", description = "返回条数（1~500）", example = "200")
            int limit
    ) {
        int cappedLimit = clamp(limit, 1, 500);
        PageRequest page = PageRequest.of(0, cappedLimit, Sort.by(Sort.Direction.DESC, "createdAt"));
        List<NotificationDlqEntity> entries = resolved == null
                ? repository.findAll(page).getContent()
                : repository.findByResolved(resolved, page);

        List<NotificationDlqResponse> data = entries.stream()
                .map(NotificationDlqResponse::fromEntity)
                .toList();
        return ApiResponse.ok(data);
    }

    @GetMapping("/summary")
    @Operation(summary = "DLQ 概览", description = "返回 DLQ 总数/未解决/已解决数量，以及最近一次尝试时间。")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "成功"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = "服务器内部错误", content = @Content)
    })
    public ApiResponse<NotificationDlqSummary> summary() {
        long openCount = repository.countByResolved(false);
        long resolvedCount = repository.countByResolved(true);

        Instant latestAttemptAt = repository.findAll(PageRequest.of(0, 1, Sort.by(Sort.Direction.DESC, "lastAttemptAt")))
                .stream()
                .findFirst()
                .map(NotificationDlqEntity::getLastAttemptAt)
                .orElse(null);

        Instant latestOpenAttemptAt = repository.findByResolved(false, PageRequest.of(0, 1, Sort.by(Sort.Direction.DESC, "lastAttemptAt")))
                .stream()
                .findFirst()
                .map(NotificationDlqEntity::getLastAttemptAt)
                .orElse(null);

        return ApiResponse.ok(new NotificationDlqSummary(
                openCount + resolvedCount,
                openCount,
                resolvedCount,
                latestAttemptAt,
                latestOpenAttemptAt
        ));
    }

    @PostMapping("/{id}/retry")
    @Operation(summary = "重试单条", description = "对指定 DLQ 条目执行一次重试发送。")
    @Parameter(name = "id", description = "DLQ 条目 ID", required = true, example = "1")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "成功"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "重试失败", content = @Content),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "DLQ 条目不存在", content = @Content),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = "服务器内部错误", content = @Content)
    })
    public ApiResponse<Void> retry(@PathVariable Long id) {
        NotificationDlqEntity entity = repository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "DLQ entry not found"));

        boolean ok = dispatcherService.retryDlq(entity);
        if (!ok) {
            NotificationDlqEntity refreshed = repository.findById(id).orElse(entity);
            String reason = refreshed.getFailureReason();
            if (reason != null && !reason.isBlank()) {
                String shortReason = reason.length() > 300 ? reason.substring(0, 300) : reason;
                throw new ResponseStatusException(BAD_REQUEST, "Retry failed: " + shortReason);
            }
            throw new ResponseStatusException(BAD_REQUEST, "Retry failed");
        }
        return ApiResponse.ok();
    }

    @PostMapping("/{id}/resolve")
    @Operation(summary = "标记已解决", description = "将指定 DLQ 条目标记为已解决（resolved=true）。")
    @Parameter(name = "id", description = "DLQ 条目 ID", required = true, example = "1")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "成功"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "DLQ 条目不存在", content = @Content),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = "服务器内部错误", content = @Content)
    })
    public ApiResponse<Void> resolve(@PathVariable Long id) {
        NotificationDlqEntity entity = repository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "DLQ entry not found"));
        entity.setResolved(true);
        entity.setResolvedAt(Instant.now());
        repository.save(entity);
        return ApiResponse.ok();
    }

    @PostMapping("/resolve-all")
    @Operation(summary = "全部标记已解决", description = "将所有未解决 DLQ 条目统一标记为已解决。")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "成功"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = "服务器内部错误", content = @Content)
    })
    public ApiResponse<ResolveAllResponse> resolveAll() {
        int resolvedCount = repository.resolveAll(Instant.now());
        return ApiResponse.ok(new ResolveAllResponse(resolvedCount));
    }

    @PostMapping("/retry-all")
    @Operation(summary = "批量重试", description = "批量重试部分未解决 DLQ 条目（按 createdAt 升序），用于快速恢复通知链路。")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "成功"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = "服务器内部错误", content = @Content)
    })
    public ApiResponse<RetryAllResponse> retryAll(@RequestParam(defaultValue = "50") int limit) {
        int cappedLimit = clamp(limit, 1, 200);
        List<NotificationDlqEntity> entries = repository.findByResolved(false,
                PageRequest.of(0, cappedLimit, Sort.by(Sort.Direction.ASC, "createdAt"))
        );

        int processed = 0;
        int successCount = 0;
        int failureCount = 0;
        for (NotificationDlqEntity entry : entries) {
            processed++;
            boolean ok = dispatcherService.retryDlq(entry);
            if (ok) {
                successCount++;
            } else {
                failureCount++;
            }
        }

        return ApiResponse.ok(new RetryAllResponse(processed, successCount, failureCount));
    }

    @Schema(description = "通知 DLQ 条目响应")
    public record NotificationDlqResponse(
            @Schema(description = "DLQ 条目 ID", example = "1") Long id,
            @Schema(description = "事件类型", example = "ALERT_TRIGGERED") NotificationEventType eventType,
            @Schema(description = "模板格式", example = "MARKDOWN") NotificationTemplateFormat format,
            @Schema(description = "标题") String title,
            @Schema(description = "正文") String body,
            @Schema(description = "原始 payload（JSON 字符串）") String payload,
            @Schema(description = "失败原因（可为空）") String failureReason,
            @Schema(description = "重试次数", example = "1") int retryCount,
            @Schema(description = "最近一次尝试时间（可为空）") Instant lastAttemptAt,
            @Schema(description = "通道 ID（可为空）", example = "1") Long channelId,
            @Schema(description = "通道名称（可为空）", example = "飞书告警群") String channelName,
            @Schema(description = "是否已解决", example = "false") boolean resolved,
            @Schema(description = "解决时间（可为空）") Instant resolvedAt,
            @Schema(description = "创建时间") Instant createdAt,
            @Schema(description = "模板类型（字符串，可为空）", example = "ERROR_RATE_SPIKE") String templateType
    ) {
        public static NotificationDlqResponse fromEntity(NotificationDlqEntity entity) {
            return new NotificationDlqResponse(
                    entity.getId(),
                    entity.getEventType(),
                    entity.getFormat(),
                    entity.getTitle(),
                    entity.getBody(),
                    entity.getPayload(),
                    entity.getFailureReason(),
                    entity.getRetryCount(),
                    entity.getLastAttemptAt(),
                    entity.getChannelId(),
                    entity.getChannelName(),
                    entity.isResolved(),
                    entity.getResolvedAt(),
                    entity.getCreatedAt(),
                    entity.getTemplateType() == null ? null : entity.getTemplateType().name()
            );
        }
    }

    @Schema(description = "DLQ 全部标记请求（保留结构，当前未使用）")
    public record ResolveAllRequest(
            @NotNull
            @Schema(description = "是否已解决", example = "true")
            Boolean resolved
    ) {
    }

    @Schema(description = "DLQ 全部标记结果")
    public record ResolveAllResponse(
            @Schema(description = "本次标记数量", example = "10")
            int resolvedCount
    ) {
    }

    @Schema(description = "DLQ 批量重试结果")
    public record RetryAllResponse(
            @Schema(description = "处理条数", example = "50") int processed,
            @Schema(description = "成功条数", example = "45") int successCount,
            @Schema(description = "失败条数", example = "5") int failureCount
    ) {
    }

    @Schema(description = "DLQ 概览")
    public record NotificationDlqSummary(
            @Schema(description = "总数", example = "100") long totalCount,
            @Schema(description = "未解决数量", example = "20") long openCount,
            @Schema(description = "已解决数量", example = "80") long resolvedCount,
            @Schema(description = "最近一次尝试时间（全量）") Instant latestAttemptAt,
            @Schema(description = "最近一次尝试时间（未解决）") Instant latestOpenAttemptAt
    ) {
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }
}
