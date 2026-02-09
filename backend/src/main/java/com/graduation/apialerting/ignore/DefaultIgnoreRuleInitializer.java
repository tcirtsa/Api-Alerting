package com.graduation.apialerting.ignore;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class DefaultIgnoreRuleInitializer implements ApplicationRunner {

    private final GlobalIgnoreRuleRepository repository;

    public DefaultIgnoreRuleInitializer(GlobalIgnoreRuleRepository repository) {
        this.repository = repository;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (repository.count() > 0) {
            return;
        }

        repository.saveAll(List.of(
                create("/actuator", MatchType.PREFIX),
                create("/health", MatchType.PREFIX),
                create("/metrics", MatchType.PREFIX)
        ));
    }

    private GlobalIgnoreRuleEntity create(String pattern, MatchType matchType) {
        GlobalIgnoreRuleEntity entity = new GlobalIgnoreRuleEntity();
        entity.setPattern(pattern);
        entity.setMatchType(matchType);
        entity.setEnabled(true);
        return entity;
    }
}
