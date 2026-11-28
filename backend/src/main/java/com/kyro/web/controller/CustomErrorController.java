package com.kyro.web.controller;

import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.boot.web.servlet.error.ErrorController;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;

@Controller
public class CustomErrorController implements ErrorController {

    @RequestMapping("/error")
    public String handleError(HttpServletRequest request, HttpServletResponse response) {
        Object status = request.getAttribute(RequestDispatcher.ERROR_STATUS_CODE);
        if (status != null) {
            int statusCode = Integer.parseInt(status.toString());
            response.setStatus(statusCode);
            if (statusCode == 400) return "errors/400";
            if (statusCode == 403) return "errors/403";
            if (statusCode == 404) return "errors/404";
            if (statusCode == 429) return "errors/429";
            if (statusCode >= 500) return "errors/500";
        }
        return "errors/500";
    }

    @GetMapping("/error/400")
    public String error400(HttpServletResponse response) {
        response.setStatus(400);
        return "errors/400";
    }

    @GetMapping("/error/403")
    public String error403(HttpServletResponse response) {
        response.setStatus(403);
        return "errors/403";
    }

    @GetMapping("/error/404")
    public String error404(HttpServletResponse response) {
        response.setStatus(404);
        return "errors/404";
    }

    @GetMapping("/error/429")
    public String error429(HttpServletResponse response) {
        response.setStatus(429);
        return "errors/429";
    }

    @GetMapping("/error/500")
    public String error500(HttpServletResponse response) {
        response.setStatus(500);
        return "errors/500";
    }
}
