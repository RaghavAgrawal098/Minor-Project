package com.kyro.exam;

import com.kyro.common.ApiException;
import com.kyro.common.PageResponse;
import com.kyro.common.Paging;
import com.kyro.common.uploads.UploadValidator;
import com.kyro.exam.dto.ExamDtos.*;
import com.kyro.security.SessionUser;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;
import java.util.Set;

@RestController
@RequestMapping("/api/teacher/exams")
@RequiredArgsConstructor
public class TeacherExamController {

    private static final Set<String> SORT = Set.of("createdAt", "startsAt", "title", "status");

    private final TeacherExamService exams;
    private final QuestionService questions;
    private final UploadValidator uploads;

    @GetMapping
    public PageResponse<TeacherExamResponse> list(@AuthenticationPrincipal SessionUser me, @RequestParam(required = false) Integer page,
                                                  @RequestParam(required = false) Integer size, @RequestParam(required = false) String sort) {
        return exams.list(me, Paging.of(page, size, sort, SORT, Sort.by(Sort.Direction.DESC, "createdAt")));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public TeacherExamResponse create(@AuthenticationPrincipal SessionUser me, @Valid @RequestBody ExamRequest req) {
        return exams.create(me, req);
    }

    @GetMapping("/{id}")
    public TeacherExamResponse get(@AuthenticationPrincipal SessionUser me, @PathVariable Long id) {
        return exams.get(me, id);
    }

    @PostMapping("/{id}/publish")
    public TeacherExamResponse publish(@AuthenticationPrincipal SessionUser me, @PathVariable Long id) {
        return exams.publish(me, id);
    }

    @PostMapping("/{id}/close")
    public TeacherExamResponse close(@AuthenticationPrincipal SessionUser me, @PathVariable Long id) {
        return exams.close(me, id);
    }

    @PostMapping("/{id}/release-results")
    public ReleaseResponse release(@AuthenticationPrincipal SessionUser me, @PathVariable Long id) {
        return exams.release(me, id);
    }

    @GetMapping("/{id}/results")
    public PageResponse<ResultRow> results(@AuthenticationPrincipal SessionUser me, @PathVariable Long id,
                                           @RequestParam(required = false) Integer page, @RequestParam(required = false) Integer size) {
        return exams.results(me, id, Paging.of(page, size == null ? 50 : size, null, Set.of(), Sort.by(Sort.Direction.DESC, "startedAt")));
    }

    // ---- questions
    @GetMapping("/{id}/questions")
    public List<TeacherQuestion> listQuestions(@AuthenticationPrincipal SessionUser me, @PathVariable Long id) {
        return questions.list(me, id);
    }

    @PostMapping("/{id}/questions")
    @ResponseStatus(HttpStatus.CREATED)
    public TeacherQuestion addQuestion(@AuthenticationPrincipal SessionUser me, @PathVariable Long id, @Valid @RequestBody QuestionRequest req) {
        return questions.add(me, id, req);
    }

    @PostMapping("/{id}/questions/import-pdf")
    public ImportResult importPdf(@AuthenticationPrincipal SessionUser me, @PathVariable Long id, @RequestParam("file") MultipartFile file) {
        uploads.requirePdf(file);
        try {
            return questions.importPdf(me, id, file.getInputStream());
        } catch (IOException e) {
            throw ApiException.badRequest("Could not read that PDF.");
        }
    }

    @PostMapping("/{id}/questions/{questionId}/move")
    public void move(@AuthenticationPrincipal SessionUser me, @PathVariable Long id, @PathVariable Long questionId, @RequestParam String direction) {
        questions.move(me, id, questionId, direction);
    }

    @DeleteMapping("/{id}/questions/{questionId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteQuestion(@AuthenticationPrincipal SessionUser me, @PathVariable Long id, @PathVariable Long questionId) {
        questions.delete(me, id, questionId);
    }
}
