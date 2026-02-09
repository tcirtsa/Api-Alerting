package com.graduation.apialerting.notification;

import com.graduation.apialerting.common.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.data.domain.Sort;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;

import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.NOT_FOUND;

@RestController
@RequestMapping("/api/v1/notification-channels")
@Tag(name = "通知", description = "通知通道：配置邮件/飞书/钉钉/企业微信等通道，并支持发送测试通知")
public class NotificationChannelController {

    private final NotificationChannelRepository repository;
    private final NotificationDispatcherService dispatcherService;

    public NotificationChannelController(
            NotificationChannelRepository repository,
            NotificationDispatcherService dispatcherService
    ) {
        this.repository = repository;
        this.dispatcherService = dispatcherService;
    }

    @GetMapping
    @Operation(summary = "通道列表", description = "返回所有通知通道（按 id 倒序）。")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "成功"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = "服务器内部错误", content = @Content)
    })
    public ApiResponse<List<NotificationChannelResponse>> list() {
        List<NotificationChannelResponse> data = repository.findAll(Sort.by(Sort.Direction.DESC, "id"))
                .stream()
                .map(NotificationChannelResponse::fromEntity)
                .toList();
        return ApiResponse.ok(data);
    }

    @PostMapping
    @Operation(summary = "创建通道", description = "创建通知通道。Webhook 类型需提供 webhookUrl；EMAIL 类型需提供 SMTP 配置。")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "成功"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "参数错误/配置不完整", content = @Content),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = "服务器内部错误", content = @Content)
    })
    public ApiResponse<NotificationChannelResponse> create(@Valid @RequestBody CreateNotificationChannelRequest request) {
        NotificationChannelType type = request.type();
        if (isWebhookType(type)) {
            if (isBlank(request.webhookUrl())) {
                throw new ResponseStatusException(BAD_REQUEST, "webhookUrl is required for webhook channels");
            }
        }
        if (type == NotificationChannelType.EMAIL) {
            if (isBlank(request.smtpHost())) {
                throw new ResponseStatusException(BAD_REQUEST, "smtpHost is required for EMAIL");
            }
            if (request.smtpPort() == null || request.smtpPort() <= 0) {
                throw new ResponseStatusException(BAD_REQUEST, "smtpPort is required for EMAIL");
            }
            if (isBlank(request.smtpFrom())) {
                throw new ResponseStatusException(BAD_REQUEST, "smtpFrom is required for EMAIL");
            }
            if (isBlank(request.smtpTo())) {
                throw new ResponseStatusException(BAD_REQUEST, "smtpTo is required for EMAIL");
            }
            if (!isBlank(request.smtpUsername()) && isBlank(request.smtpPassword())) {
                throw new ResponseStatusException(BAD_REQUEST, "smtpPassword is required when smtpUsername is set");
            }
        }

        NotificationChannelEntity entity = new NotificationChannelEntity();
        entity.setName(request.name().trim());
        entity.setType(type);
        entity.setWebhookUrl(isWebhookType(type) ? normalize(request.webhookUrl()) : null);
        if (type == NotificationChannelType.EMAIL) {
            entity.setSmtpHost(normalize(request.smtpHost()));
            entity.setSmtpPort(request.smtpPort());
            entity.setSmtpUsername(normalize(request.smtpUsername()));
            entity.setSmtpPassword(normalize(request.smtpPassword()));
            entity.setSmtpFrom(normalize(request.smtpFrom()));
            entity.setSmtpTo(normalize(request.smtpTo()));
            entity.setSmtpUseTls(request.smtpUseTls() != null ? request.smtpUseTls() : Boolean.TRUE);
        } else {
            entity.setSmtpHost(null);
            entity.setSmtpPort(null);
            entity.setSmtpUsername(null);
            entity.setSmtpPassword(null);
            entity.setSmtpFrom(null);
            entity.setSmtpTo(null);
            entity.setSmtpUseTls(null);
        }
        entity.setEnabled(true);

        return ApiResponse.ok(NotificationChannelResponse.fromEntity(repository.save(entity)));
    }

    @PutMapping("/{id}")
    @Operation(summary = "更新通道", description = "更新通知通道配置（Webhook/SMTP）。")
    @Parameter(name = "id", description = "通道 ID", required = true, example = "1")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "成功"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "参数错误/配置不完整", content = @Content),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "通道不存在", content = @Content),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = "服务器内部错误", content = @Content)
    })
    public ApiResponse<NotificationChannelResponse> update(
            @PathVariable Long id,
            @Valid @RequestBody UpdateNotificationChannelRequest request
    ) {
        NotificationChannelEntity entity = repository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Channel not found"));
        NotificationChannelType type = request.type();
        if (isWebhookType(type)) {
            if (isBlank(request.webhookUrl())) {
                throw new ResponseStatusException(BAD_REQUEST, "webhookUrl is required for webhook channels");
            }
        }
        if (type == NotificationChannelType.EMAIL) {
            if (isBlank(request.smtpHost())) {
                throw new ResponseStatusException(BAD_REQUEST, "smtpHost is required for EMAIL");
            }
            if (request.smtpPort() == null || request.smtpPort() <= 0) {
                throw new ResponseStatusException(BAD_REQUEST, "smtpPort is required for EMAIL");
            }
            if (isBlank(request.smtpFrom())) {
                throw new ResponseStatusException(BAD_REQUEST, "smtpFrom is required for EMAIL");
            }
            if (isBlank(request.smtpTo())) {
                throw new ResponseStatusException(BAD_REQUEST, "smtpTo is required for EMAIL");
            }
            if (!isBlank(request.smtpUsername()) && isBlank(request.smtpPassword())) {
                if (entity.getSmtpPassword() == null || entity.getSmtpPassword().isBlank()) {
                    throw new ResponseStatusException(BAD_REQUEST, "smtpPassword is required when smtpUsername is set");
                }
            }
        }

        entity.setName(request.name().trim());
        entity.setType(type);
        entity.setWebhookUrl(isWebhookType(type) ? normalize(request.webhookUrl()) : null);
        if (type == NotificationChannelType.EMAIL) {
            entity.setSmtpHost(normalize(request.smtpHost()));
            entity.setSmtpPort(request.smtpPort());
            String smtpUsername = normalize(request.smtpUsername());
            String smtpPassword = normalize(request.smtpPassword());
            entity.setSmtpUsername(smtpUsername);
            if (smtpUsername != null) {
                if (smtpPassword != null) {
                    entity.setSmtpPassword(smtpPassword);
                }
            } else {
                entity.setSmtpPassword(null);
            }
            entity.setSmtpFrom(normalize(request.smtpFrom()));
            entity.setSmtpTo(normalize(request.smtpTo()));
            if (request.smtpUseTls() != null) {
                entity.setSmtpUseTls(request.smtpUseTls());
            } else if (entity.getSmtpUseTls() == null) {
                entity.setSmtpUseTls(Boolean.TRUE);
            }
        } else {
            entity.setSmtpHost(null);
            entity.setSmtpPort(null);
            entity.setSmtpUsername(null);
            entity.setSmtpPassword(null);
            entity.setSmtpFrom(null);
            entity.setSmtpTo(null);
            entity.setSmtpUseTls(null);
        }

        NotificationChannelEntity saved = repository.save(entity);
        return ApiResponse.ok(NotificationChannelResponse.fromEntity(saved));
    }

    @PostMapping("/{id}/enable")
    @Operation(summary = "启用通道", description = "启用指定通知通道。")
    @Parameter(name = "id", description = "通道 ID", required = true, example = "1")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "成功"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "通道不存在", content = @Content),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = "服务器内部错误", content = @Content)
    })
    public ApiResponse<Void> enable(@PathVariable Long id) {
        NotificationChannelEntity entity = repository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Channel not found"));
        entity.setEnabled(true);
        repository.save(entity);
        return ApiResponse.ok();
    }

    @PostMapping("/{id}/disable")
    @Operation(summary = "停用通道", description = "停用指定通知通道。")
    @Parameter(name = "id", description = "通道 ID", required = true, example = "1")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "成功"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "通道不存在", content = @Content),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = "服务器内部错误", content = @Content)
    })
    public ApiResponse<Void> disable(@PathVariable Long id) {
        NotificationChannelEntity entity = repository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Channel not found"));
        entity.setEnabled(false);
        repository.save(entity);
        return ApiResponse.ok();
    }

    @PostMapping("/{id}/test")
    @Operation(summary = "发送测试通知", description = "对指定通道发送一条测试消息，用于验证配置是否正确。")
    @Parameter(name = "id", description = "通道 ID", required = true, example = "1")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "成功"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "发送失败/配置错误", content = @Content),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "通道不存在", content = @Content),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = "服务器内部错误", content = @Content)
    })
    public ApiResponse<Void> test(@PathVariable Long id) {
        NotificationChannelEntity entity = repository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Channel not found"));

        boolean ok = dispatcherService.sendTest(entity);
        if (!ok) {
            String reason = entity.getLastFailureReason();
            if (reason != null && !reason.isBlank()) {
                String shortReason = reason.length() > 300 ? reason.substring(0, 300) : reason;
                throw new ResponseStatusException(BAD_REQUEST, "Send failed: " + shortReason);
            }
            throw new ResponseStatusException(BAD_REQUEST, "Send failed");
        }
        return ApiResponse.ok();
    }

    @Schema(description = "创建通知通道请求")
    public record CreateNotificationChannelRequest(
            @NotBlank @Size(max = 128)
            @Schema(description = "通道名称", example = "飞书告警群")
            String name,
            @NotNull
            @Schema(description = "通道类型", example = "FEISHU")
            NotificationChannelType type,
            @Size(max = 1024)
            @Schema(description = "Webhook URL：非 EMAIL 类型必填", example = "https://open.feishu.cn/open-apis/bot/v2/hook/xxxx")
            String webhookUrl,
            @Size(max = 256)
            @Schema(description = "SMTP Host：EMAIL 类型必填", example = "smtp.qq.com")
            String smtpHost,
            @Min(1)
            @Schema(description = "SMTP 端口：EMAIL 类型必填", example = "465")
            Integer smtpPort,
            @Size(max = 256)
            @Schema(description = "SMTP 用户名（可选）", example = "user@qq.com")
            String smtpUsername,
            @Size(max = 512)
            @Schema(description = "SMTP 密码/授权码（当 smtpUsername 有值时必填）", example = "******")
            String smtpPassword,
            @Size(max = 256)
            @Schema(description = "发件人地址：EMAIL 类型必填", example = "user@qq.com")
            String smtpFrom,
            @Size(max = 1024)
            @Schema(description = "收件人列表（逗号分隔）：EMAIL 类型必填", example = "a@xx.com,b@xx.com")
            String smtpTo,
            @Schema(description = "是否使用 TLS（EMAIL 类型可选，默认 true）", example = "true")
            Boolean smtpUseTls
    ) {
    }

    @Schema(description = "更新通知通道请求")
    public record UpdateNotificationChannelRequest(
            @NotBlank @Size(max = 128)
            @Schema(description = "通道名称", example = "飞书告警群")
            String name,
            @NotNull
            @Schema(description = "通道类型", example = "EMAIL")
            NotificationChannelType type,
            @Size(max = 1024)
            @Schema(description = "Webhook URL：非 EMAIL 类型必填", example = "https://webhook.site/xxxx")
            String webhookUrl,
            @Size(max = 256)
            @Schema(description = "SMTP Host：EMAIL 类型必填", example = "smtp.qq.com")
            String smtpHost,
            @Min(1)
            @Schema(description = "SMTP 端口：EMAIL 类型必填", example = "465")
            Integer smtpPort,
            @Size(max = 256)
            @Schema(description = "SMTP 用户名（可选）", example = "user@qq.com")
            String smtpUsername,
            @Size(max = 512)
            @Schema(description = "SMTP 密码/授权码（当 smtpUsername 有值时必填；为空则沿用旧值）", example = "******")
            String smtpPassword,
            @Size(max = 256)
            @Schema(description = "发件人地址：EMAIL 类型必填", example = "user@qq.com")
            String smtpFrom,
            @Size(max = 1024)
            @Schema(description = "收件人列表（逗号分隔）：EMAIL 类型必填", example = "a@xx.com,b@xx.com")
            String smtpTo,
            @Schema(description = "是否使用 TLS（EMAIL 类型可选）", example = "true")
            Boolean smtpUseTls
    ) {
    }

    @Schema(description = "通知通道响应")
    public record NotificationChannelResponse(
            @Schema(description = "通道 ID", example = "1") Long id,
            @Schema(description = "通道名称", example = "飞书告警群") String name,
            @Schema(description = "通道类型", example = "FEISHU") NotificationChannelType type,
            @Schema(description = "是否启用", example = "true") boolean enabled,
            @Schema(description = "Webhook URL（Webhook 类型返回）", example = "https://webhook.site/xxxx") String webhookUrl,
            @Schema(description = "SMTP Host（EMAIL 类型返回）", example = "smtp.qq.com") String smtpHost,
            @Schema(description = "SMTP 端口（EMAIL 类型返回）", example = "465") Integer smtpPort,
            @Schema(description = "SMTP 用户名（EMAIL 类型返回）", example = "user@qq.com") String smtpUsername,
            @Schema(description = "发件人（EMAIL 类型返回）", example = "user@qq.com") String smtpFrom,
            @Schema(description = "收件人（EMAIL 类型返回）", example = "a@xx.com,b@xx.com") String smtpTo,
            @Schema(description = "是否使用 TLS（EMAIL 类型返回）", example = "true") Boolean smtpUseTls,
            @Schema(description = "最近一次成功发送时间（可为空）") Instant lastSuccessAt,
            @Schema(description = "最近一次失败发送时间（可为空）") Instant lastFailureAt,
            @Schema(description = "最近一次失败原因（可为空）") String lastFailureReason
    ) {
        public static NotificationChannelResponse fromEntity(NotificationChannelEntity e) {
            return new NotificationChannelResponse(
                    e.getId(),
                    e.getName(),
                    e.getType(),
                    e.isEnabled(),
                    e.getWebhookUrl(),
                    e.getSmtpHost(),
                    e.getSmtpPort(),
                    e.getSmtpUsername(),
                    e.getSmtpFrom(),
                    e.getSmtpTo(),
                    e.getSmtpUseTls(),
                    e.getLastSuccessAt(),
                    e.getLastFailureAt(),
                    e.getLastFailureReason()
            );
        }
    }

    private static boolean isWebhookType(NotificationChannelType type) {
        return type != NotificationChannelType.EMAIL;
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private static String normalize(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
