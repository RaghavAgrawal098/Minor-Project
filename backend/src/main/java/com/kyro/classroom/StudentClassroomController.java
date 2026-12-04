package com.kyro.classroom;

import com.kyro.classroom.dto.ClassroomDtos.*;
import com.kyro.security.RateLimiterService;
import com.kyro.security.SessionUser;
import com.kyro.common.ApiException;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/student/classrooms")
@RequiredArgsConstructor
public class StudentClassroomController {

    private final ClassroomService service;
    private final RateLimiterService rateLimiter;

    @GetMapping
    public List<StudentClassroomResponse> list(@AuthenticationPrincipal SessionUser me) {
        return service.studentClassrooms(me);
    }

    @PostMapping("/join/{code}")
    public JoinResponse join(@AuthenticationPrincipal SessionUser me, @PathVariable String code) {
        if (!rateLimiter.allow(RateLimiterService.Bucket.JOIN_CODE, String.valueOf(me.id()))) {
            throw ApiException.tooMany("Too many join attempts. Please wait and try again.");
        }
        return service.join(me, code);
    }
}
