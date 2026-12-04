package com.kyro.common;

import com.fasterxml.jackson.annotation.JsonInclude;
import org.springframework.http.HttpStatus;

import java.util.Map;

/**
 * The single JSON error shape of the API.
 * {@code error} is a stable machine code (snake_case of the HTTP status), {@code message} is human readable.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ApiError(String error, String message, Map<String, String> fieldErrors) {

    public static ApiError of(HttpStatus status, String message) {
        return new ApiError(code(status), message, null);
    }

    public static ApiError of(HttpStatus status, String message, Map<String, String> fieldErrors) {
        return new ApiError(code(status), message, fieldErrors == null || fieldErrors.isEmpty() ? null : fieldErrors);
    }

    public static String code(HttpStatus status) {
        return status.name().toLowerCase();
    }
}
