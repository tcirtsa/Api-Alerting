package com.graduation.apialerting.demo;

import com.graduation.apialerting.common.ApiResponse;
import io.swagger.v3.oas.annotations.Hidden;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.Enumeration;
import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/demo")
@Hidden
public class DemoApiController {

    private static final long MAX_DELAY_MS = 15000;

    @GetMapping("/ping")
    public ApiResponse<Map<String, Object>> ping() {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("status", "ok");
        data.put("time", Instant.now().toString());
        return ApiResponse.ok(data);
    }

    @PostMapping("/echo")
    public ApiResponse<Map<String, Object>> echoPost(@RequestBody(required = false) String body, HttpServletRequest request) {
        return ApiResponse.ok(buildEcho("POST", body, request));
    }

    @PutMapping("/echo")
    public ApiResponse<Map<String, Object>> echoPut(@RequestBody(required = false) String body, HttpServletRequest request) {
        return ApiResponse.ok(buildEcho("PUT", body, request));
    }

    @PatchMapping("/echo")
    public ApiResponse<Map<String, Object>> echoPatch(@RequestBody(required = false) String body, HttpServletRequest request) {
        return ApiResponse.ok(buildEcho("PATCH", body, request));
    }

    @RequestMapping(value = "/latency", method = {RequestMethod.GET, RequestMethod.POST, RequestMethod.PUT})
    public ApiResponse<Map<String, Object>> latency(
            @RequestParam(defaultValue = "500") long ms,
            HttpServletRequest request
    ) {
        long delayMs = sanitizeDelay(ms);
        sleep(delayMs);

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("method", request.getMethod());
        data.put("delayMs", delayMs);
        data.put("time", Instant.now().toString());
        return ApiResponse.ok(data);
    }

    @RequestMapping(value = "/fail", method = {RequestMethod.GET, RequestMethod.POST, RequestMethod.PUT, RequestMethod.PATCH})
    public ResponseEntity<ApiResponse<Map<String, Object>>> fail(
            @RequestParam(defaultValue = "500") int code,
            @RequestParam(defaultValue = "0") long delayMs,
            HttpServletRequest request
    ) {
        long safeDelay = sanitizeDelay(delayMs);
        sleep(safeDelay);

        int statusCode = normalizeFailureStatus(code);

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("method", request.getMethod());
        data.put("status", statusCode);
        data.put("delayMs", safeDelay);
        data.put("time", Instant.now().toString());

        ApiResponse<Map<String, Object>> payload = new ApiResponse<>(
                statusCode,
                "Demo failure",
                data,
                System.currentTimeMillis()
        );

        return ResponseEntity.status(statusCode).body(payload);
    }

    private Map<String, Object> buildEcho(String method, String body, HttpServletRequest request) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("method", method);
        data.put("body", body == null ? "" : body);
        data.put("headers", extractHeaders(request));
        data.put("time", Instant.now().toString());
        return data;
    }

    private Map<String, String> extractHeaders(HttpServletRequest request) {
        Map<String, String> headers = new LinkedHashMap<>();
        Enumeration<String> names = request.getHeaderNames();
        if (names == null) {
            return headers;
        }
        while (names.hasMoreElements()) {
            String name = names.nextElement();
            if (name == null || name.isBlank()) {
                continue;
            }
            headers.put(name, request.getHeader(name));
        }
        return headers;
    }

    private long sanitizeDelay(long delayMs) {
        if (delayMs < 0) {
            return 0;
        }
        return Math.min(delayMs, MAX_DELAY_MS);
    }

    private int normalizeFailureStatus(int code) {
        int normalized = code;
        if (normalized < 100 || normalized > 599) {
            normalized = 500;
        }
        if (normalized < 400) {
            normalized = 500;
        }
        return normalized;
    }

    private void sleep(long delayMs) {
        if (delayMs <= 0) {
            return;
        }
        try {
            Thread.sleep(delayMs);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
