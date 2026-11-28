package com.kyro.web.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.ResponseBody;

import java.util.Map;

@Controller
public class MainController {

    @GetMapping("/")
    public String index() {
        return "index";
    }

    @GetMapping("/healthz")
    @ResponseBody
    public ResponseEntity<Map<String, String>> healthz() {
        return ResponseEntity.ok(Map.of("status", "ok"));
    }

    @GetMapping("/join/{code}")
    public String joinShortcut(@PathVariable("code") String code) {
        return "redirect:/student/classrooms/join/" + code;
    }

    @GetMapping("/dashboard/admin")
    public String adminDashboard() {
        return "admin/dashboard";
    }
}
