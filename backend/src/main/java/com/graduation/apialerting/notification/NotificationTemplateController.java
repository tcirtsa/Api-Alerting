package com.graduation.apialerting.notification;

import com.graduation.apialerting.common.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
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

import static org.springframework.http.HttpStatus.NOT_FOUND;

@RestController
@RequestMapping("/api/v1/notification-templates")
@Tag(name = "通知", description = "通知模板：配置告警触发/恢复等事件的消息格式与内容")
public class NotificationTemplateController {

    private final NotificationTemplateRepository repository;

    public NotificationTemplateController(NotificationTemplateRepository repository) {
        this.repository = repository;
    }

    @GetMapping
    @Operation(summary = "模板列表", description = "返回所有通知模板（按 id 倒序）。")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "成功"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = "服务器内部错误", content = @Content)
    })
    public ApiResponse<List<NotificationTemplateResponse>> list() {
        List<NotificationTemplateResponse> data = repository.findAll(Sort.by(Sort.Direction.DESC, "id"))
                .stream()
                .map(NotificationTemplateResponse::fromEntity)
                .toList();
        return ApiResponse.ok(data);
    }

    @PostMapping
    @Operation(summary = "创建模板", description = "创建一条通知模板（默认启用）。")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "成功"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "参数错误", content = @Content),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = "服务器内部错误", content = @Content)
    })
    public ApiResponse<NotificationTemplateResponse> create(@Valid @RequestBody CreateNotificationTemplateRequest request) {
        NotificationTemplateEntity entity = new NotificationTemplateEntity();
        entity.setEventType(request.eventType());
        entity.setFormat(request.format());
        entity.setTitleTemplate(request.titleTemplate());
        entity.setBodyTemplate(request.bodyTemplate());
        entity.setEnabled(true);

        return ApiResponse.ok(NotificationTemplateResponse.fromEntity(repository.save(entity)));
    }

    @PutMapping("/{id}")
    @Operation(summary = "更新模板", description = "更新指定模板的事件类型、格式与内容。")
    @Parameter(name = "id", description = "模板 ID", required = true, example = "1")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "成功"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "参数错误", content = @Content),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "模板不存在", content = @Content),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = "服务器内部错误", content = @Content)
    })
    public ApiResponse<NotificationTemplateResponse> update(@PathVariable Long id, @Valid @RequestBody UpdateNotificationTemplateRequest request) {
        NotificationTemplateEntity entity = repository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Template not found"));
        entity.setEventType(request.eventType());
        entity.setFormat(request.format());
        entity.setTitleTemplate(request.titleTemplate());
        entity.setBodyTemplate(request.bodyTemplate());

        return ApiResponse.ok(NotificationTemplateResponse.fromEntity(repository.save(entity)));
    }

    @PostMapping("/{id}/enable")
    @Operation(summary = "启用模板", description = "启用指定模板。")
    @Parameter(name = "id", description = "模板 ID", required = true, example = "1")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "成功"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "模板不存在", content = @Content),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = "服务器内部错误", content = @Content)
    })
    public ApiResponse<Void> enable(@PathVariable Long id) {
        NotificationTemplateEntity entity = repository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Template not found"));
        entity.setEnabled(true);
        repository.save(entity);
        return ApiResponse.ok();
    }

    @PostMapping("/{id}/disable")
    @Operation(summary = "停用模板", description = "停用指定模板。")
    @Parameter(name = "id", description = "模板 ID", required = true, example = "1")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "成功"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "模板不存在", content = @Content),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = "服务器内部错误", content = @Content)
    })
    public ApiResponse<Void> disable(@PathVariable Long id) {
        NotificationTemplateEntity entity = repository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Template not found"));
        entity.setEnabled(false);
        repository.save(entity);
        return ApiResponse.ok();
    }

    @Schema(description = "创建通知模板请求")
    public record CreateNotificationTemplateRequest(
            @NotNull
            @Schema(description = "事件类型", example = "ALERT_TRIGGERED")
            NotificationEventType eventType,
            @NotNull
            @Schema(description = "模板格式", example = "MARKDOWN")
            NotificationTemplateFormat format,
            @Size(max = 512)
            @Schema(description = "标题模板（可为空）", example = "[{{serviceName}}] 告警触发 {{httpMethod}} {{route}}")
            String titleTemplate,
            @NotBlank @Size(max = 12000)
            @Schema(description = "正文模板（支持变量占位符）", example = "服务: {{serviceName}}\n环境: {{environment}}\n接口: {{httpMethod}} {{route}}")
            String bodyTemplate
    ) {
    }

    @Schema(description = "更新通知模板请求")
    public record UpdateNotificationTemplateRequest(
            @NotNull
            @Schema(description = "事件类型", example = "ALERT_RECOVERED")
            NotificationEventType eventType,
            @NotNull
            @Schema(description = "模板格式", example = "TEXT")
            NotificationTemplateFormat format,
            @Size(max = 512)
            @Schema(description = "标题模板（可为空）", example = "[{{serviceName}}] 告警恢复 {{httpMethod}} {{route}}")
            String titleTemplate,
            @NotBlank @Size(max = 12000)
            @Schema(description = "正文模板（支持变量占位符）", example = "告警已恢复: {{alertId}}")
            String bodyTemplate
    ) {
    }

    @Schema(description = "通知模板响应")
    public record NotificationTemplateResponse(
            @Schema(description = "模板 ID", example = "1") Long id,
            @Schema(description = "事件类型", example = "ALERT_TRIGGERED") NotificationEventType eventType,
            @Schema(description = "模板格式", example = "MARKDOWN") NotificationTemplateFormat format,
            @Schema(description = "是否启用", example = "true") boolean enabled,
            @Schema(description = "标题模板", example = "[{{serviceName}}] 告警触发 {{httpMethod}} {{route}}") String titleTemplate,
            @Schema(description = "正文模板") String bodyTemplate,
            @Schema(description = "创建时间") Instant createdAt,
            @Schema(description = "更新时间") Instant updatedAt
    ) {
        public static NotificationTemplateResponse fromEntity(NotificationTemplateEntity entity) {
            return new NotificationTemplateResponse(
                    entity.getId(),
                    entity.getEventType(),
                    entity.getFormat(),
                    entity.isEnabled(),
                    entity.getTitleTemplate(),
                    entity.getBodyTemplate(),
                    entity.getCreatedAt(),
                    entity.getUpdatedAt()
            );
        }
    }
}
