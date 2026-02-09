package com.graduation.apialerting.ignore;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface GlobalIgnoreRuleRepository extends JpaRepository<GlobalIgnoreRuleEntity, Long> {
    List<GlobalIgnoreRuleEntity> findByEnabledTrue();
    List<GlobalIgnoreRuleEntity> findByEnabledTrueOrderByIdDesc();
}
