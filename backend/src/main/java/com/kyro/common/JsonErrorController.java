package com.kyro.common;

import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.boot.web.servlet.error.ErrorController;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Replaces Boot's whitelabel/HTML error page: every container-level error is JSON too. */
@RestController
public class JsonErrorController implements ErrorController {

    @RequestMapping("/error")
    public ResponseEntity<ApiError> error(HttpServletRequest request) {
        Object code = request.getAttribute(RequestDispatcher.ERROR_STATUS_CODE);
        HttpStatus status = HttpStatus.INTERNAL_SERVER_ERROR;
        if (code instanceof Integer c) {
            HttpStatus resolved = HttpStatus.resolve(c);
            if (resolved != null) status = resolved;
        }
        String message = status.is5xxServerError() ? "Something went wrong. Please try again." : status.getReasonPhrase();
        return ResponseEntity.status(status).body(ApiError.of(status, message));
    }
}
