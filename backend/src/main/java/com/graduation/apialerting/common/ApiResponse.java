package com.graduation.apialerting.common;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(
        name = "ApiResponse",
        description = "统一响应包装：code=0 表示成功；code=1 表示业务失败。HTTP 状态码用于表达协议层错误（400/404/500 等）。data 为实际业务数据，t 为服务器时间戳（毫秒）。"
)
public record ApiResponse<T>(
        @Schema(description = "业务码：0=成功；1=失败", example = "0") int code,
        @Schema(description = "提示信息：成功为 OK，失败为错误原因", example = "OK") String message,
        @Schema(description = "实际业务数据（泛型）") T data,
        @Schema(description = "服务器时间戳（毫秒）", example = "1710000000000") long t
) {
    public static <T> ApiResponse<T> ok(T data) {
        return new ApiResponse<>(0, "OK", data, System.currentTimeMillis());
    }

    public static ApiResponse<Void> ok() {
        return ok(null);
    }

    public static <T> ApiResponse<T> error(int code, String message) {
        return new ApiResponse<>(code, message, null, System.currentTimeMillis());
    }
}
