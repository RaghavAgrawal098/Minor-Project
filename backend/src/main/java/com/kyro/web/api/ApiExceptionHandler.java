package com.kyro.web.api;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Turns exceptions thrown by the /api controllers into small JSON bodies of the
 * form {"error": "..."} so the React frontend can show a useful message.
 * Scoped to this package only, so the server-rendered (Thymeleaf) pages are unaffected.
 */
@RestControllerAdvice(basePackages = "com.kyro.web.api")
public class ApiExceptionHandler {

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<Map<String, Object>> handleStatus(ResponseStatusException ex) {
        String reason = ex.getReason() != null ? ex.getReason() : "Request failed.";
        return ResponseEntity.status(ex.getStatusCode()).body(Map.of("error", reason));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, Object>> handleValidation(MethodArgumentNotValidException ex) {
        List<String> errors = ex.getBindingResult().getFieldErrors().stream()
                .map(FieldError::getDefaultMessage)
                .filter(Objects::nonNull)
                .toList();
        String first = errors.isEmpty() ? "Validation failed." : errors.get(0);
        return ResponseEntity.badRequest().body(Map.of("error", first, "errors", errors));
    }

    @ExceptionHandler({HttpMessageNotReadableException.class, NumberFormatException.class})
    public ResponseEntity<Map<String, Object>> handleBadBody(Exception ex) {
        return ResponseEntity.badRequest().body(Map.of("error", "Malformed request."));
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<Map<String, Object>> handleTooLarge(MaxUploadSizeExceededException ex) {
        return ResponseEntity.badRequest().body(Map.of("error", "That file is too large to upload (max 10 MB)."));
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<Map<String, Object>> handleConflict(DataIntegrityViolationException ex) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(Map.of("error", "That record already exists or conflicts with existing data."));
    }
}
