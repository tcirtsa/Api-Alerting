package com.graduation.apialerting.ops;

import com.graduation.apialerting.alert.AlertEngineProperties;
import org.springframework.stereotype.Service;

import java.time.Instant;

@Service
public class AlertEngineOpsService {

    private final AlertEngineProperties props;

    public AlertEngineOpsService(AlertEngineProperties props) {
        this.props = props;
    }

    public AlertEngineStatus getStatus() {
        return new AlertEngineStatus(
                Instant.now(),
                props.getFixedDelayMs(),
                props.getCurrentWindowSeconds(),
                props.getBaselineWindowSeconds(),
                props.getNoTrafficWindowSeconds()
        );
    }
}
