package com.graduation.apialerting.catalog;

import com.fasterxml.jackson.databind.JsonNode;
import com.graduation.apialerting.api.ApiEndpointEntity;
import com.graduation.apialerting.api.ApiEndpointRepository;
import com.graduation.apialerting.api.ApiEndpointResponse;
import com.graduation.apialerting.common.ApiResponse;
import com.graduation.apialerting.policy.PolicyGeneratorService;
import com.graduation.apialerting.subscription.MonitorSubscriptionEntity;
import com.graduation.apialerting.subscription.MonitorSubscriptionRepository;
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
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.NOT_FOUND;

@RestController
@RequestMapping("/api/v1/environments")
@Tag(name = "项目", description = "项目目录：环境（Environment），并支持在环境维度管理 API")
public class EnvironmentController {

    private final EnvironmentRepository environmentRepository;
    private final ServiceRepository serviceRepository;
    private final ApiEndpointRepository apiEndpointRepository;
    private final MonitorSubscriptionRepository subscriptionRepository;
    private final PolicyGeneratorService policyGeneratorService;

    public EnvironmentController(
            EnvironmentRepository environmentRepository,
            ServiceRepository serviceRepository,
            ApiEndpointRepository apiEndpointRepository,
            MonitorSubscriptionRepository subscriptionRepository,
            PolicyGeneratorService policyGeneratorService
    ) {
        this.environmentRepository = environmentRepository;
        this.serviceRepository = serviceRepository;
        this.apiEndpointRepository = apiEndpointRepository;
        this.subscriptionRepository = subscriptionRepository;
        this.policyGeneratorService = policyGeneratorService;
    }

    @GetMapping
    @Operation(summary = "环境列表", description = "返回环境列表；serviceId 可选，用于按服务过滤。")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "成功"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = "服务器内部错误", content = @Content)
    })
    public ApiResponse<List<EnvironmentResponse>> list(
            @RequestParam(required = false)
            @Parameter(name = "serviceId", description = "服务 ID（可选）", example = "1")
            Long serviceId
    ) {
        List<EnvironmentEntity> entities;
        if (serviceId == null) {
            entities = environmentRepository.findAll(Sort.by(Sort.Direction.ASC, "name"));
        } else {
            entities = environmentRepository.findByServiceId(serviceId)
                    .stream()
                    .sorted(Comparator.comparing(EnvironmentEntity::getName))
                    .toList();
        }

        return ApiResponse.ok(entities.stream().map(EnvironmentResponse::fromEntity).toList());
    }

    @PostMapping
    @Operation(summary = "创建环境", description = "在指定服务下创建环境（Environment），可选填写 baseUrl。")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "成功"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "参数错误", content = @Content),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "服务不存在", content = @Content),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = "服务器内部错误", content = @Content)
    })
    public ApiResponse<EnvironmentResponse> create(@Valid @RequestBody CreateEnvironmentRequest request) {
        if (!serviceRepository.existsById(request.serviceId())) {
            throw new ResponseStatusException(NOT_FOUND, "Service not found");
        }

        EnvironmentEntity entity = new EnvironmentEntity();
        entity.setServiceId(request.serviceId());
        entity.setName(request.name());
        entity.setBaseUrl(request.baseUrl() != null && request.baseUrl().isBlank() ? null : request.baseUrl());

        return ApiResponse.ok(EnvironmentResponse.fromEntity(environmentRepository.save(entity)));
    }

    @GetMapping("/{id}/apis")
    @Operation(summary = "环境下 API 列表", description = "查询某个环境下已发现/手工创建的 API 列表，支持按 httpMethod 过滤，并可选择包含已忽略项。")
    @Parameter(name = "id", description = "环境 ID", required = true, example = "1")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "成功"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "环境不存在", content = @Content),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = "服务器内部错误", content = @Content)
    })
    public ApiResponse<List<ApiEndpointResponse>> listApis(
            @PathVariable Long id,
            @RequestParam(defaultValue = "true")
            @Parameter(name = "includeIgnored", description = "是否包含已忽略 API", example = "true")
            boolean includeIgnored,
            @RequestParam(required = false)
            @Parameter(name = "httpMethod", description = "HTTP 方法过滤（可选）", example = "GET")
            String httpMethod
    ) {
        EnvContext ctx = loadContext(id);

        List<ApiEndpointResponse> data = apiEndpointRepository
                .findByServiceNameAndEnvironment(ctx.serviceName(), ctx.environmentName())
                .stream()
                .filter(e -> includeIgnored || !e.isIgnored())
                .filter(e -> httpMethod == null || httpMethod.isBlank() || httpMethod.equalsIgnoreCase(e.getHttpMethod()))
                .sorted(Comparator.comparing(ApiEndpointEntity::getHttpMethod).thenComparing(ApiEndpointEntity::getRoute))
                .map(ApiEndpointResponse::fromEntity)
                .toList();

        return ApiResponse.ok(data);
    }

    @PostMapping("/{id}/apis")
    @Operation(summary = "手动创建 API", description = "在某环境下手动创建/补录一个 API 端点，并确保生成默认策略（若命中订阅）。")
    @Parameter(name = "id", description = "环境 ID", required = true, example = "1")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "成功"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "参数错误", content = @Content),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "环境不存在", content = @Content),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = "服务器内部错误", content = @Content)
    })
    public ApiResponse<ApiEndpointResponse> createApi(@PathVariable Long id, @Valid @RequestBody CreateApiRequest request) {
        EnvContext ctx = loadContext(id);

        String method = normalizeHttpMethod(request.httpMethod());
        String route = normalizeRoute(request.route());

        ApiEndpointEntity entity = apiEndpointRepository
                .findByServiceNameAndEnvironmentAndHttpMethodAndRoute(ctx.serviceName(), ctx.environmentName(), method, route)
                .orElseGet(() -> {
                    ApiEndpointEntity e = new ApiEndpointEntity();
                    e.setServiceName(ctx.serviceName());
                    e.setEnvironment(ctx.environmentName());
                    e.setHttpMethod(method);
                    e.setRoute(route);
                    e.setIgnored(false);
                    e.setSampleCount(0);
                    return e;
                });

        ApiEndpointEntity saved = apiEndpointRepository.save(entity);
        ensurePoliciesForEndpoint(saved);
        return ApiResponse.ok(ApiEndpointResponse.fromEntity(saved));
    }

    @PostMapping("/{id}/apis/import-openapi")
    @Operation(summary = "导入 OpenAPI", description = "导入 OpenAPI/Swagger JSON 规范，批量创建 API 端点，并为命中的订阅补齐默认策略。")
    @Parameter(name = "id", description = "环境 ID", required = true, example = "1")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "成功"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "OpenAPI 解析失败/无有效接口", content = @Content),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "环境不存在", content = @Content),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = "服务器内部错误", content = @Content)
    })
    public ApiResponse<ImportOpenApiResponse> importOpenApi(@PathVariable Long id, @RequestBody JsonNode spec) {
        EnvContext ctx = loadContext(id);

        List<OperationKey> operations = collectOperations(spec);
        if (operations.isEmpty()) {
            throw new ResponseStatusException(BAD_REQUEST, "Invalid OpenAPI spec: no operations found");
        }

        List<ApiEndpointEntity> existing = apiEndpointRepository.findByServiceNameAndEnvironment(ctx.serviceName(), ctx.environmentName());
        Map<String, ApiEndpointEntity> existingMap = new HashMap<>();
        for (ApiEndpointEntity e : existing) {
            existingMap.put(key(e.getHttpMethod(), e.getRoute()), e);
        }

        int created = 0;
        int skippedExisting = 0;
        for (OperationKey op : operations) {
            String k = key(op.httpMethod(), op.route());
            if (existingMap.containsKey(k)) {
                skippedExisting++;
                continue;
            }

            ApiEndpointEntity e = new ApiEndpointEntity();
            e.setServiceName(ctx.serviceName());
            e.setEnvironment(ctx.environmentName());
            e.setHttpMethod(op.httpMethod());
            e.setRoute(op.route());
            e.setIgnored(false);
            e.setSampleCount(0);
            ApiEndpointEntity saved = apiEndpointRepository.save(e);
            existingMap.put(k, saved);
            ensurePoliciesForEndpoint(saved);
            created++;
        }

        return ApiResponse.ok(new ImportOpenApiResponse(operations.size(), created, skippedExisting));
    }

    private EnvContext loadContext(Long environmentId) {
        EnvironmentEntity env = environmentRepository.findById(environmentId)
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Environment not found"));

        ServiceEntity service = serviceRepository.findById(env.getServiceId())
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Service not found"));

        return new EnvContext(service.getName(), env.getName());
    }

    private record EnvContext(String serviceName, String environmentName) {
    }

    private void ensurePoliciesForEndpoint(ApiEndpointEntity endpoint) {
        if (endpoint == null || endpoint.isIgnored()) {
            return;
        }

        List<MonitorSubscriptionEntity> subs = subscriptionRepository
                .findByServiceNameAndEnvironmentAndEnabledTrue(endpoint.getServiceName(), endpoint.getEnvironment());
        for (MonitorSubscriptionEntity sub : subs) {
            if (!sub.matchesRoute(endpoint.getRoute())) {
                continue;
            }
            policyGeneratorService.ensureDefaultPolicies(sub.getId(), endpoint.getId());
        }
    }

    private static final Set<String> OPENAPI_METHODS = Set.of(
            "get",
            "post",
            "put",
            "delete",
            "patch",
            "head",
            "options",
            "trace"
    );

    private static List<OperationKey> collectOperations(JsonNode spec) {
        if (spec == null || spec.isNull() || !spec.isObject()) {
            return List.of();
        }

        JsonNode paths = spec.get("paths");
        if (paths == null || paths.isNull() || !paths.isObject()) {
            return List.of();
        }

        JsonNode basePathNode = spec.get("basePath");
        final String basePath = normalizeBasePath(
                (basePathNode != null && basePathNode.isTextual()) ? basePathNode.asText() : ""
        );

        List<OperationKey> ops = new ArrayList<>();
        Set<String> seen = new HashSet<>();

        paths.fields().forEachRemaining((pathEntry) -> {
            String path = pathEntry.getKey();
            JsonNode pathItem = pathEntry.getValue();
            if (pathItem == null || pathItem.isNull() || !pathItem.isObject()) {
                return;
            }

            pathItem.fields().forEachRemaining((methodEntry) -> {
                String method = methodEntry.getKey();
                if (method == null) {
                    return;
                }
                String lower = method.toLowerCase(Locale.ROOT);
                if (!OPENAPI_METHODS.contains(lower)) {
                    return;
                }

                String route = joinPaths(basePath, path);
                String upperMethod = lower.toUpperCase(Locale.ROOT);
                String k = key(upperMethod, route);
                if (seen.add(k)) {
                    ops.add(new OperationKey(upperMethod, route));
                }
            });
        });

        return ops;
    }

    private static String normalizeHttpMethod(String httpMethod) {
        String m = httpMethod == null ? "" : httpMethod.trim();
        if (m.isEmpty()) {
            throw new ResponseStatusException(BAD_REQUEST, "httpMethod is required");
        }
        String upper = m.toUpperCase(Locale.ROOT);
        return switch (upper) {
            case "GET", "POST", "PUT", "DELETE", "PATCH", "HEAD", "OPTIONS", "TRACE" -> upper;
            default -> throw new ResponseStatusException(BAD_REQUEST, "Invalid httpMethod: " + httpMethod);
        };
    }

    private static String normalizeRoute(String route) {
        String r = route == null ? "" : route.trim();
        if (r.isEmpty()) {
            throw new ResponseStatusException(BAD_REQUEST, "route is required");
        }
        if (!r.startsWith("/")) {
            r = "/" + r;
        }
        return r;
    }

    private static String normalizeBasePath(String basePath) {
        if (basePath == null) {
            return "";
        }

        String bp = basePath.trim();
        if (bp.isEmpty() || "/".equals(bp)) {
            return "";
        }

        if (!bp.startsWith("/")) {
            bp = "/" + bp;
        }

        if (bp.endsWith("/")) {
            bp = bp.substring(0, bp.length() - 1);
        }

        return bp;
    }

    private static String joinPaths(String basePath, String path) {
        String bp = normalizeBasePath(basePath);
        String p = path == null ? "" : path.trim();
        if (p.isEmpty()) {
            return bp.isEmpty() ? "/" : bp;
        }
        if (!p.startsWith("/")) {
            p = "/" + p;
        }
        String combined = bp + p;
        return combined.isEmpty() ? "/" : combined;
    }

    private static String key(String method, String route) {
        return method + " " + route;
    }

    @Schema(description = "创建环境请求")
    public record CreateEnvironmentRequest(
            @NotNull
            @Schema(description = "所属服务 ID", example = "1")
            Long serviceId,
            @NotBlank @Size(max = 64)
            @Schema(description = "环境名称", example = "prod")
            String name,
            @Size(max = 512)
            @Schema(description = "环境 baseUrl（可选，用于合成探测）", example = "https://api.example.com")
            String baseUrl
    ) {
    }

    @Schema(description = "环境响应")
    public record EnvironmentResponse(
            @Schema(description = "环境 ID", example = "1") Long id,
            @Schema(description = "所属服务 ID", example = "1") Long serviceId,
            @Schema(description = "环境名称", example = "prod") String name,
            @Schema(description = "baseUrl（可为空）", example = "https://api.example.com") String baseUrl
    ) {
        public static EnvironmentResponse fromEntity(EnvironmentEntity entity) {
            return new EnvironmentResponse(entity.getId(), entity.getServiceId(), entity.getName(), entity.getBaseUrl());
        }
    }

    @Schema(description = "手动创建 API 请求")
    public record CreateApiRequest(
            @NotBlank @Size(max = 16)
            @Schema(description = "HTTP 方法", example = "GET")
            String httpMethod,
            @NotBlank @Size(max = 512)
            @Schema(description = "路由（以 / 开头）", example = "/api/orders")
            String route
    ) {
    }

    @Schema(description = "导入 OpenAPI 结果")
    public record ImportOpenApiResponse(
            @Schema(description = "规范中解析到的操作数", example = "120") int operations,
            @Schema(description = "本次新建 API 数", example = "80") int created,
            @Schema(description = "已存在跳过数", example = "40") int skippedExisting
    ) {
    }

    private record OperationKey(
            String httpMethod,
            String route
    ) {
    }
}
