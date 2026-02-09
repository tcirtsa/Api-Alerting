package com.graduation.apialerting.catalog;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface EnvironmentRepository extends JpaRepository<EnvironmentEntity, Long> {
    List<EnvironmentEntity> findByServiceId(Long serviceId);
}
