package com.graduation.apialerting.common;

import com.graduation.apialerting.common.exception.BusinessException;
import com.graduation.apialerting.common.exception.ResourceNotFoundException;
import io.swagger.v3.oas.annotations.Hidden;
import jakarta.validation.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.server.ResponseStatusException;

@RestControllerAdvice
@Hidden
public class RestExceptionHandler {

    private static final Logger logger = LoggerFactory.getLogger(
        RestExceptionHandler.class
    );

    /**
     * 处理方法参数验证异常
     */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiResponse<Void>> handle(
        MethodArgumentNotValidException e
    ) {
        String msg = e
            .getBindingResult()
            .getFieldErrors()
            .stream()
            .findFirst()
            .map(fe -> fe.getField() + ": " + fe.getDefaultMessage())
            .orElse("Validation failed");
        logger.warn("Method argument validation failed: {}", msg);
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(
            ApiResponse.error(1, msg)
        );
    }

    /**
     * 处理约束违反异常
     */
    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ApiResponse<Void>> handle(
        ConstraintViolationException e
    ) {
        String msg = e
            .getConstraintViolations()
            .stream()
            .findFirst()
            .map(v -> v.getMessage())
            .orElse("Validation failed");
        logger.warn("Constraint violation: {}", msg);
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(
            ApiResponse.error(1, msg)
        );
    }

    /**
     * 处理业务异常
     */
    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<ApiResponse<Void>> handle(BusinessException e) {
        logger.warn("Business exception occurred: {}", e.getMessage());
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(
            ApiResponse.error(1, e.getMessage())
        );
    }

    /**
     * 处理资源不存在异常
     */
    @ExceptionHandler(ResourceNotFoundException.class)
    public ResponseEntity<ApiResponse<Void>> handle(
        ResourceNotFoundException e
    ) {
        logger.warn("Resource not found: {}", e.getMessage());
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(
            ApiResponse.error(1, e.getMessage())
        );
    }

    /**
     * 处理Spring的ResponseStatusException
     */
    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<ApiResponse<Void>> handle(ResponseStatusException e) {
        String msg = e.getReason() != null ? e.getReason() : e.getMessage();
        logger.warn("Response status exception: {}", msg);
        return ResponseEntity.status(e.getStatusCode()).body(
            ApiResponse.error(1, msg)
        );
    }

    /**
     * 处理所有未捕获的异常
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiResponse<Void>> handle(Exception e) {
        logger.error("Unexpected exception occurred", e);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(
            ApiResponse.error(
                1,
                "系统内部错误，请联系管理员"
            )
        );
    }
}
