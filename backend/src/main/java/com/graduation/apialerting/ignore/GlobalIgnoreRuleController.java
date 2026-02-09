package com.graduation.apialerting.ignore;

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
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

import static org.springframework.http.HttpStatus.NOT_FOUND;

@RestController
@RequestMapping("/api/v1/global-ignore-rules")
@Tag(name = "忽略规则", description = "全局忽略规则：用于过滤不需要监控/告警的路由（如健康检查、静态资源等）")
public class GlobalIgnoreRuleController {

    private final GlobalIgnoreRuleRepository repository;
    private final GlobalIgnoreRuleService ruleService;

    public GlobalIgnoreRuleController(GlobalIgnoreRuleRepository repository, GlobalIgnoreRuleService ruleService) {
        this.repository = repository;
        this.ruleService = ruleService;
    }

    @GetMapping
    @Operation(summary = "规则列表", description = "返回所有全局忽略规则（按 id 倒序）。")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "成功"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = "服务器内部错误", content = @Content)
    })
    public ApiResponse<List<GlobalIgnoreRuleResponse>> list() {
        return ApiResponse.ok(
                repository.findAll(Sort.by(Sort.Direction.DESC, "id"))
                        .stream()
                        .map(GlobalIgnoreRuleResponse::fromEntity)
                        .toList()
        );
    }

    @GetMapping("/match")
    @Operation(summary = "匹配检测", description = "检查某个 route 是否命中任意启用的忽略规则，并返回命中的规则信息。")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "成功"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = "服务器内部错误", content = @Content)
    })
    public ApiResponse<MatchResponse> match(
            @RequestParam
            @Parameter(name = "route", description = "要检测的路由", required = true, example = "/health")
            String route
    ) {
        GlobalIgnoreRuleEntity matched = ruleService.findMatchedRule(route);
        if (matched == null) {
            return ApiResponse.ok(new MatchResponse(false, null));
        }
        return ApiResponse.ok(new MatchResponse(true, GlobalIgnoreRuleResponse.fromEntity(matched)));
    }

    @PostMapping
    @Operation(summary = "创建规则", description = "创建一条新的全局忽略规则（默认启用）。")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "成功"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "参数错误", content = @Content),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = "服务器内部错误", content = @Content)
    })
    public ApiResponse<GlobalIgnoreRuleResponse> create(@Valid @RequestBody CreateGlobalIgnoreRuleRequest request) {
        GlobalIgnoreRuleEntity entity = new GlobalIgnoreRuleEntity();
        entity.setPattern(request.pattern());
        entity.setMatchType(request.matchType());
        entity.setEnabled(true);
        return ApiResponse.ok(GlobalIgnoreRuleResponse.fromEntity(repository.save(entity)));
    }

    @PostMapping("/{id}/enable")
    @Operation(summary = "启用规则", description = "启用指定规则。")
    @Parameter(name = "id", description = "规则 ID", required = true, example = "1")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "成功"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "规则不存在", content = @Content),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = "服务器内部错误", content = @Content)
    })
    public ApiResponse<Void> enable(@PathVariable Long id) {
        GlobalIgnoreRuleEntity entity = repository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Rule not found"));
        entity.setEnabled(true);
        repository.save(entity);
        return ApiResponse.ok();
    }

    @PostMapping("/{id}/disable")
    @Operation(summary = "停用规则", description = "停用指定规则。")
    @Parameter(name = "id", description = "规则 ID", required = true, example = "1")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "成功"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "规则不存在", content = @Content),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = "服务器内部错误", content = @Content)
    })
    public ApiResponse<Void> disable(@PathVariable Long id) {
        GlobalIgnoreRuleEntity entity = repository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Rule not found"));
        entity.setEnabled(false);
        repository.save(entity);
        return ApiResponse.ok();
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "删除规则", description = "删除指定规则。")
    @Parameter(name = "id", description = "规则 ID", required = true, example = "1")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "成功"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "规则不存在", content = @Content),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = "服务器内部错误", content = @Content)
    })
    public ApiResponse<Void> delete(@PathVariable Long id) {
        GlobalIgnoreRuleEntity entity = repository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Rule not found"));
        repository.delete(entity);
        return ApiResponse.ok();
    }

    @Schema(description = "创建全局忽略规则请求")
    public record CreateGlobalIgnoreRuleRequest(
            @NotBlank @Size(max = 512)
            @Schema(description = "匹配模式：前缀或正则表达式", example = "/health")
            String pattern,
            @NotNull
            @Schema(description = "匹配类型：PREFIX=前缀；REGEX=正则", example = "PREFIX")
            MatchType matchType
    ) {
    }

    @Schema(description = "忽略规则匹配检测结果")
    public record MatchResponse(
            @Schema(description = "是否命中", example = "true") boolean matched,
            @Schema(description = "命中的规则（未命中则为空）") GlobalIgnoreRuleResponse rule
    ) {
    }

    @Schema(description = "全局忽略规则响应")
    public record GlobalIgnoreRuleResponse(
            @Schema(description = "规则 ID", example = "1") Long id,
            @Schema(description = "匹配模式", example = "/health") String pattern,
            @Schema(description = "匹配类型", example = "PREFIX") MatchType matchType,
            @Schema(description = "是否启用", example = "true") boolean enabled
    ) {
        public static GlobalIgnoreRuleResponse fromEntity(GlobalIgnoreRuleEntity entity) {
            return new GlobalIgnoreRuleResponse(entity.getId(), entity.getPattern(), entity.getMatchType(), entity.isEnabled());
        }
    }
}
