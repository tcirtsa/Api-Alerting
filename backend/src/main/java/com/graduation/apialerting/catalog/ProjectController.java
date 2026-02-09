package com.graduation.apialerting.catalog;

import com.graduation.apialerting.alert.AlertRepository;
import com.graduation.apialerting.api.ApiEndpointEntity;
import com.graduation.apialerting.api.ApiEndpointRepository;
import com.graduation.apialerting.common.ApiResponse;
import com.graduation.apialerting.ingest.ApiEventRepository;
import com.graduation.apialerting.policy.PolicyRepository;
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
import jakarta.validation.constraints.Size;
import org.springframework.data.domain.Sort;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

import static org.springframework.http.HttpStatus.NOT_FOUND;

@RestController
@RequestMapping("/api/v1/projects")
@Tag(name = "项目", description = "项目管理：项目 -> 服务 -> 环境 的层级目录")
public class ProjectController {

    private final ProjectRepository repository;
    private final ServiceRepository serviceRepository;
    private final EnvironmentRepository environmentRepository;
    private final ApiEndpointRepository apiEndpointRepository;
    private final MonitorSubscriptionRepository subscriptionRepository;
    private final PolicyRepository policyRepository;
    private final AlertRepository alertRepository;
    private final ApiEventRepository apiEventRepository;

    public ProjectController(
            ProjectRepository repository,
            ServiceRepository serviceRepository,
            EnvironmentRepository environmentRepository,
            ApiEndpointRepository apiEndpointRepository,
            MonitorSubscriptionRepository subscriptionRepository,
            PolicyRepository policyRepository,
            AlertRepository alertRepository,
            ApiEventRepository apiEventRepository
    ) {
        this.repository = repository;
        this.serviceRepository = serviceRepository;
        this.environmentRepository = environmentRepository;
        this.apiEndpointRepository = apiEndpointRepository;
        this.subscriptionRepository = subscriptionRepository;
        this.policyRepository = policyRepository;
        this.alertRepository = alertRepository;
        this.apiEventRepository = apiEventRepository;
    }

    @GetMapping
    @Operation(summary = "项目列表", description = "返回所有项目（按 name 升序）。")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "成功"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = "服务器内部错误", content = @Content)
    })
    public ApiResponse<List<ProjectResponse>> list() {
        List<ProjectResponse> data = repository.findAll(Sort.by(Sort.Direction.ASC, "name"))
                .stream()
                .map(ProjectResponse::fromEntity)
                .toList();
        return ApiResponse.ok(data);
    }

    @PostMapping
    @Operation(summary = "创建项目", description = "创建一个项目。")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "成功"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "参数错误", content = @Content),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = "服务器内部错误", content = @Content)
    })
    public ApiResponse<ProjectResponse> create(@Valid @RequestBody CreateProjectRequest request) {
        ProjectEntity entity = new ProjectEntity();
        entity.setName(request.name());
        return ApiResponse.ok(ProjectResponse.fromEntity(repository.save(entity)));
    }

    @DeleteMapping("/{id}")
    @Transactional
    @Operation(summary = "删除项目", description = "删除项目，并级联清理其下的服务、环境、订阅、策略、告警、事件数据。")
    @Parameter(name = "id", description = "项目 ID", required = true, example = "1")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "成功"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "项目不存在", content = @Content),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = "服务器内部错误", content = @Content)
    })
    public ApiResponse<Void> delete(@PathVariable Long id) {
        ProjectEntity project = repository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Project not found"));

        List<ServiceEntity> services = serviceRepository.findByProjectId(id);
        for (ServiceEntity service : services) {
            List<EnvironmentEntity> environments = environmentRepository.findByServiceId(service.getId());
            for (EnvironmentEntity env : environments) {
                String serviceName = service.getName();
                String environmentName = env.getName();

                List<MonitorSubscriptionEntity> subs = subscriptionRepository
                        .findByServiceNameAndEnvironment(serviceName, environmentName);
                for (MonitorSubscriptionEntity sub : subs) {
                    policyRepository.deleteBySubscriptionId(sub.getId());
                    alertRepository.deleteBySubscriptionId(sub.getId());
                }
                if (!subs.isEmpty()) {
                    subscriptionRepository.deleteAll(subs);
                }

                List<ApiEndpointEntity> endpoints = apiEndpointRepository
                        .findByServiceNameAndEnvironment(serviceName, environmentName);
                for (ApiEndpointEntity endpoint : endpoints) {
                    if (endpoint.getId() != null) {
                        policyRepository.deleteByApiEndpointId(endpoint.getId());
                        alertRepository.deleteByApiEndpointId(endpoint.getId());
                    }
                }
                if (!endpoints.isEmpty()) {
                    apiEndpointRepository.deleteAll(endpoints);
                }

                apiEventRepository.deleteByServiceNameAndEnvironment(serviceName, environmentName);
            }
            if (!environments.isEmpty()) {
                environmentRepository.deleteAll(environments);
            }
        }

        if (!services.isEmpty()) {
            serviceRepository.deleteAll(services);
        }

        repository.delete(project);
        return ApiResponse.ok();
    }

    @Schema(description = "创建项目请求")
    public record CreateProjectRequest(
            @NotBlank @Size(max = 128)
            @Schema(description = "项目名称", example = "电商平台")
            String name
    ) {
    }

    @Schema(description = "项目响应")
    public record ProjectResponse(
            @Schema(description = "项目 ID", example = "1") Long id,
            @Schema(description = "项目名称", example = "电商平台") String name
    ) {
        public static ProjectResponse fromEntity(ProjectEntity entity) {
            return new ProjectResponse(entity.getId(), entity.getName());
        }
    }
}
