package com.graduation.apialerting.api;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ApiEndpointRepository extends JpaRepository<ApiEndpointEntity, Long> {
    List<ApiEndpointEntity> findByServiceNameAndEnvironment(String serviceName, String environment);

    void deleteByServiceNameAndEnvironment(String serviceName, String environment);

    Optional<ApiEndpointEntity> findByServiceNameAndEnvironmentAndHttpMethodAndRoute(
            String serviceName,
            String environment,
            String httpMethod,
            String route
    );
}
