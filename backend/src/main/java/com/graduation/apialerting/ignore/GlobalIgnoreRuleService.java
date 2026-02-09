package com.graduation.apialerting.ignore;

import org.springframework.stereotype.Service;

import java.util.List;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

@Service
public class GlobalIgnoreRuleService {

    private final GlobalIgnoreRuleRepository repository;

    public GlobalIgnoreRuleService(GlobalIgnoreRuleRepository repository) {
        this.repository = repository;
    }

    public boolean shouldIgnore(String route) {
        return findMatchedRule(route) != null;
    }

    public GlobalIgnoreRuleEntity findMatchedRule(String route) {
        if (route == null || route.isBlank()) {
            return null;
        }

        List<GlobalIgnoreRuleEntity> rules = repository.findByEnabledTrueOrderByIdDesc();
        for (GlobalIgnoreRuleEntity rule : rules) {
            if (rule.getMatchType() == MatchType.PREFIX) {
                if (route.startsWith(rule.getPattern())) {
                    return rule;
                }
                continue;
            }

            if (rule.getMatchType() == MatchType.REGEX) {
                try {
                    if (Pattern.compile(rule.getPattern()).matcher(route).find()) {
                        return rule;
                    }
                } catch (PatternSyntaxException ignored) {
                }
            }
        }

        return null;
    }
}
