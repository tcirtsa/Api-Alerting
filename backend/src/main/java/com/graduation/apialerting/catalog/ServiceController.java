package com.graduation.apialerting.catalog;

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
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

import static org.springframework.http.HttpStatus.NOT_FOUND;

@RestController
@RequestMapping("/api/v1/services")
@Tag(name = "项目", description = "项目目录：服务（Service）")
public class ServiceController {

    private final ServiceRepository serviceRepository;
    private final ProjectRepository projectRepository;

    public ServiceController(ServiceRepository serviceRepository, ProjectRepository projectRepository) {
        this.serviceRepository = serviceRepository;
        this.projectRepository = projectRepository;
    }

    @GetMapping
    @Operation(summary = "服务列表", description = "返回服务列表；projectId 可选，用于按项目过滤。")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "成功"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = "服务器内部错误", content = @Content)
    })
    public ApiResponse<List<ServiceResponse>> list(
            @RequestParam(required = false)
            @Parameter(name = "projectId", description = "项目 ID（可选）", example = "1")
            Long projectId
    ) {
        List<ServiceEntity> entities;
        if (projectId == null) {
            entities = serviceRepository.findAll(Sort.by(Sort.Direction.ASC, "name"));
        } else {
            entities = serviceRepository.findByProjectId(projectId);
        }

        return ApiResponse.ok(entities.stream().map(ServiceResponse::fromEntity).toList());
    }

    @PostMapping
    @Operation(summary = "创建服务", description = "在指定项目下创建一个服务（Service）。")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "成功"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "参数错误", content = @Content),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "项目不存在", content = @Content),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = "服务器内部错误", content = @Content)
    })
    public ApiResponse<ServiceResponse> create(@Valid @RequestBody CreateServiceRequest request) {
        if (!projectRepository.existsById(request.projectId())) {
            throw new ResponseStatusException(NOT_FOUND, "Project not found");
        }

        ServiceEntity entity = new ServiceEntity();
        entity.setProjectId(request.projectId());
        entity.setName(request.name());
        return ApiResponse.ok(ServiceResponse.fromEntity(serviceRepository.save(entity)));
    }

    @Schema(description = "创建服务请求")
    public record CreateServiceRequest(
            @NotNull
            @Schema(description = "所属项目 ID", example = "1")
            Long projectId,
            @NotBlank @Size(max = 128)
            @Schema(description = "服务名称（Service）", example = "order-service")
            String name
    ) {
    }

    @Schema(description = "服务响应")
    public record ServiceResponse(
            @Schema(description = "服务 ID", example = "1") Long id,
            @Schema(description = "所属项目 ID", example = "1") Long projectId,
            @Schema(description = "服务名称", example = "order-service") String name
    ) {
        public static ServiceResponse fromEntity(ServiceEntity entity) {
            return new ServiceResponse(entity.getId(), entity.getProjectId(), entity.getName());
        }
    }
}
