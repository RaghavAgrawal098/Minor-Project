package com.kyro.exam;

import com.kyro.common.PageResponse;
import com.kyro.common.Paging;
import com.kyro.exam.dto.ExamDtos.*;
import com.kyro.security.SessionUser;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.Set;

@RestController
@RequestMapping("/api/student/exams")
@RequiredArgsConstructor
public class StudentExamController {

    private final StudentExamService service;

    @GetMapping
    public PageResponse<StudentExamResponse> list(@AuthenticationPrincipal SessionUser me, @RequestParam(required = false) Integer page,
                                                  @RequestParam(required = false) Integer size) {
        return service.list(me, Paging.of(page, size, null, Set.of(), Sort.by(Sort.Direction.DESC, "startsAt")));
    }

    @GetMapping("/{id}")
    public StudentExamDetailResponse detail(@AuthenticationPrincipal SessionUser me, @PathVariable Long id) {
        return service.detail(me, id);
    }

    @PostMapping("/{id}/start")
    public AttemptResponse start(@AuthenticationPrincipal SessionUser me, @PathVariable Long id) {
        return service.start(me, id);
    }

    @PostMapping("/{id}/attempt/answer")
    public SaveAnswerResponse answer(@AuthenticationPrincipal SessionUser me, @PathVariable Long id, @Valid @RequestBody SaveAnswerRequest req) {
        return service.saveAnswer(me, id, req);
    }

    @PostMapping("/{id}/attempt/submit")
    public AttemptResponse submit(@AuthenticationPrincipal SessionUser me, @PathVariable Long id) {
        return service.submit(me, id);
    }

    @GetMapping("/{id}/attempt/status")
    public AttemptStatusResponse status(@AuthenticationPrincipal SessionUser me, @PathVariable Long id) {
        return service.status(me, id);
    }

    @GetMapping("/{id}/result")
    public StudentResultResponse result(@AuthenticationPrincipal SessionUser me, @PathVariable Long id) {
        return service.result(me, id);
    }
}
