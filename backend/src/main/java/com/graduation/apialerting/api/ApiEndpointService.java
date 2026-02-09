package com.graduation.apialerting.api;

import com.graduation.apialerting.common.exception.ResourceNotFoundException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * API端点管理服务
 */
@Service
public class ApiEndpointService {

    private static final Logger logger = LoggerFactory.getLogger(ApiEndpointService.class);

    private final ApiEndpointRepository repository;

    public ApiEndpointService(ApiEndpointRepository repository) {
        this.repository = repository;
    }

    /**
     * 获取API端点列表
     *
     * @param serviceName 服务名称（可选）
     * @param environment 环境（可选）
     * @param httpMethod HTTP方法（可选）
     * @param includeIgnored 是否包含被忽略的端点
     * @return API端点响应列表
     */
    public List<ApiEndpointResponse> listApis(
            String serviceName,
            String environment,
            String httpMethod,
            boolean includeIgnored
    ) {
        logger.debug(
            "Listing APIs - serviceName: {}, environment: {}, httpMethod: {}, includeIgnored: {}",
            serviceName, environment, httpMethod, includeIgnored
        );

        List<ApiEndpointEntity> entities = repository.findAll(
            Sort.by(Sort.Direction.DESC, "lastSeenAt")
        );

        List<ApiEndpointResponse> data = entities.stream()
                .filter(e -> includeIgnored || !e.isIgnored())
                .filter(e -> serviceName == null || serviceName.isBlank() ||
                           serviceName.equals(e.getServiceName()))
                .filter(e -> environment == null || environment.isBlank() ||
                           environment.equals(e.getEnvironment()))
                .filter(e -> httpMethod == null || httpMethod.isBlank() ||
                           httpMethod.equalsIgnoreCase(e.getHttpMethod()))
                .map(ApiEndpointResponse::fromEntity)
                .toList();

        logger.debug("Found {} APIs matching criteria", data.size());
        return data;
    }

    /**
     * 标记API端点为已忽略
     *
     * @param id API端点ID
     */
    @Transactional
    public void ignoreApi(Long id) {
        logger.info("Ignoring API endpoint with id: {}", id);

        ApiEndpointEntity entity = repository.findById(id)
                .orElseThrow(() -> {
                    logger.warn("API endpoint not found with id: {}", id);
                    return new ResourceNotFoundException("API端点不存在，ID: " + id);
                });

        entity.setIgnored(true);
        repository.save(entity);

        logger.info("API endpoint {} has been ignored", id);
    }

    /**
     * 取消忽略API端点
     *
     * @param id API端点ID
     */
    @Transactional
    public void unignoreApi(Long id) {
        logger.info("Unignoring API endpoint with id: {}", id);

        ApiEndpointEntity entity = repository.findById(id)
                .orElseThrow(() -> {
                    logger.warn("API endpoint not found with id: {}", id);
                    return new ResourceNotFoundException("API端点不存在，ID: " + id);
                });

        entity.setIgnored(false);
        repository.save(entity);

        logger.info("API endpoint {} has been unignored", id);
    }
}
