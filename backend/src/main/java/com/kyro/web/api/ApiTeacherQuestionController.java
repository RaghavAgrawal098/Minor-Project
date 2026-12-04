package com.kyro.web.api;

import com.kyro.model.*;
import com.kyro.repository.*;
import com.kyro.security.UserPrincipal;
import com.kyro.service.AuditService;
import com.kyro.service.ExamService;
import com.kyro.service.QuestionImportService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.math.BigDecimal;
import java.util.*;

@RestController
@RequestMapping("/api/teacher/exams/{examId}/questions")
@RequiredArgsConstructor
public class ApiTeacherQuestionController {

    private final ExaminationRepository examRepository;
    private final QuestionRepository questionRepository;
    private final ExamService examService;
    private final AuditService auditService;
    private final QuestionImportService questionImportService;

    private static final long MAX_PDF_BYTES = 10L * 1024 * 1024; // 10 MB

    public record QuestionRequest(String text, BigDecimal marks, List<OptionDto> options) {}
    public record OptionDto(String text, boolean correct) {}

    @GetMapping
    public ResponseEntity<?> listQuestions(@PathVariable Long examId, @AuthenticationPrincipal UserPrincipal principal) {
        Examination exam = getOwnedExamOr404(examId, principal);
        List<Question> questions = questionRepository.findByExaminationIdOrderByOrderIndexAsc(exam.getId());
        return ResponseEntity.ok(questions.stream().map(this::dtoQuestion).toList());
    }

    @PostMapping
    @Transactional
    public ResponseEntity<?> addQuestion(@PathVariable Long examId, @RequestBody QuestionRequest req, @AuthenticationPrincipal UserPrincipal principal) {
        Examination exam = getOwnedExamOr404(examId, principal);
        if (!exam.isDraft()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Questions can only be added to drafts.");

        int nextOrder = questionRepository.findByExaminationIdOrderByOrderIndexAsc(exam.getId()).size();
        Question saved;
        try {
            saved = buildAndSaveQuestion(exam, req.text(), req.marks(), req.options(), nextOrder);
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage());
        }

        auditService.logAction(AuditService.QUESTION_CREATED, principal.getId(), false, exam.getInstitutionId(), "question", saved.getId(), null);
        return ResponseEntity.status(HttpStatus.CREATED).body(dtoQuestion(saved));
    }

    /**
     * Bulk-add questions to a draft exam by uploading a PDF of MCQ questions.
     *
     * Expected format per question block:
     *   1. Question text?
     *   A) Option one
     *   B) Option two *      (asterisk marks the correct option)
     *   C) Option three
     *   D) Option four
     *   Marks: 2             (optional, defaults to 1)
     *
     * Questions that fail validation (wrong option count, no single correct
     * answer, etc.) are skipped and reported back rather than aborting the
     * whole upload.
     */
    @PostMapping("/import-pdf")
    @Transactional
    public ResponseEntity<?> importFromPdf(@PathVariable Long examId, @RequestParam("file") MultipartFile file,
                                            @AuthenticationPrincipal UserPrincipal principal) {
        Examination exam = getOwnedExamOr404(examId, principal);
        if (!exam.isDraft()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Questions can only be added to drafts.");
        if (file.isEmpty()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "No file uploaded.");
        if (file.getSize() > MAX_PDF_BYTES) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "PDF is too large (max 10 MB).");
        String originalName = file.getOriginalFilename();
        if (originalName == null || !originalName.toLowerCase(Locale.ROOT).endsWith(".pdf")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Please upload a .pdf file.");
        }

        List<QuestionImportService.ParsedQuestion> parsed;
        try {
            String text = questionImportService.extractText(file.getInputStream());
            parsed = questionImportService.parse(text);
        } catch (IOException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Could not read that PDF: " + ex.getMessage());
        }

        if (parsed.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "No questions were recognized in that PDF. Make sure each question starts with a number " +
                            "(e.g. \"1.\") and each option starts with a letter (e.g. \"A)\"), with a \"*\" marking the correct one.");
        }

        int nextOrder = questionRepository.findByExaminationIdOrderByOrderIndexAsc(exam.getId()).size();
        int added = 0;
        List<Map<String, Object>> skipped = new ArrayList<>();

        for (QuestionImportService.ParsedQuestion pq : parsed) {
            List<OptionDto> options = pq.options().stream()
                    .map(o -> new OptionDto(o.text(), o.correct()))
                    .toList();
            try {
                buildAndSaveQuestion(exam, pq.text(), pq.marks(), options, nextOrder + added);
                added++;
            } catch (IllegalArgumentException ex) {
                String snippet = pq.text().length() > 60 ? pq.text().substring(0, 60) + "..." : pq.text();
                skipped.add(Map.of(
                        "line", pq.sourceLineNumber(),
                        "question", snippet,
                        "reason", ex.getMessage()
                ));
            }
        }

        if (added > 0) {
            auditService.logAction(AuditService.QUESTIONS_IMPORTED_PDF, principal.getId(), false,
                    exam.getInstitutionId(), "examination", exam.getId(), Map.of("addedCount", added));
        }

        return ResponseEntity.ok(Map.of("addedCount", added, "skipped", skipped));
    }

    /** Validates and persists one question. Throws IllegalArgumentException with a user-facing message on invalid input. */
    private Question buildAndSaveQuestion(Examination exam, String text, BigDecimal marks, List<OptionDto> options, int orderIndex) {
        if (text == null || text.isBlank()) {
            throw new IllegalArgumentException("Question text is required.");
        }
        if (marks == null || marks.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("Marks must be greater than zero.");
        }
        if (options == null || options.size() < 2 || options.size() > 6) {
            throw new IllegalArgumentException("Between 2 and 6 options required.");
        }
        long blankOptions = options.stream().filter(o -> o.text() == null || o.text().isBlank()).count();
        if (blankOptions > 0) {
            throw new IllegalArgumentException("Option text cannot be blank.");
        }
        long correctCount = options.stream().filter(OptionDto::correct).count();
        if (correctCount != 1) {
            throw new IllegalArgumentException("Exactly one option must be marked correct.");
        }

        Question q = new Question();
        q.setExamination(exam);
        q.setText(text.trim());
        q.setMarks(marks);
        q.setOrderIndex(orderIndex);

        for (int i = 0; i < options.size(); i++) {
            OptionDto o = options.get(i);
            AnswerOption opt = new AnswerOption();
            opt.setQuestion(q);
            opt.setText(o.text().trim());
            opt.setCorrect(o.correct());
            opt.setOrderIndex(i);
            q.getOptions().add(opt);
        }

        Question saved = questionRepository.save(q);
        exam.getQuestions().add(saved);
        examService.recomputeMaxMarks(exam);
        examRepository.save(exam);
        return saved;
    }

    @PostMapping("/{questionId}/move")
    @Transactional
    public ResponseEntity<?> moveQuestion(@PathVariable Long examId, @PathVariable Long questionId, @RequestParam String direction, @AuthenticationPrincipal UserPrincipal principal) {
        Examination exam = getOwnedExamOr404(examId, principal);
        if (!exam.isDraft()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Only drafts can be reordered.");
        List<Question> questions = questionRepository.findByExaminationIdOrderByOrderIndexAsc(exam.getId());
        int idx = -1;
        for (int i = 0; i < questions.size(); i++) {
            if (questions.get(i).getId().equals(questionId)) { idx = i; break; }
        }
        if (idx == -1) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Question not found");

        if ("up".equalsIgnoreCase(direction) && idx > 0) {
            swap(questions.get(idx), questions.get(idx - 1));
        } else if ("down".equalsIgnoreCase(direction) && idx < questions.size() - 1) {
            swap(questions.get(idx), questions.get(idx + 1));
        }
        return ResponseEntity.ok(Map.of("moved", true));
    }

    @DeleteMapping("/{questionId}")
    @Transactional
    public ResponseEntity<?> deleteQuestion(@PathVariable Long examId, @PathVariable Long questionId, @AuthenticationPrincipal UserPrincipal principal) {
        Examination exam = getOwnedExamOr404(examId, principal);
        if (!exam.isDraft()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Only draft questions can be deleted.");
        Question question = questionRepository.findByIdAndExaminationId(questionId, exam.getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Question not found"));

        questionRepository.delete(question);
        exam.getQuestions().remove(question);
        List<Question> remaining = questionRepository.findByExaminationIdOrderByOrderIndexAsc(exam.getId());
        for (int i = 0; i < remaining.size(); i++) {
            remaining.get(i).setOrderIndex(i);
            questionRepository.save(remaining.get(i));
        }
        examService.recomputeMaxMarks(exam);
        examRepository.save(exam);

        auditService.logAction(AuditService.QUESTION_DELETED, principal.getId(), false, exam.getInstitutionId(), "question", questionId, null);
        return ResponseEntity.ok(Map.of("deleted", true));
    }

    private void swap(Question a, Question b) {
        int temp = a.getOrderIndex();
        a.setOrderIndex(-1);
        questionRepository.saveAndFlush(a);
        a.setOrderIndex(b.getOrderIndex());
        b.setOrderIndex(temp);
        questionRepository.saveAndFlush(b);
        questionRepository.saveAndFlush(a);
    }

    private Examination getOwnedExamOr404(Long id, UserPrincipal principal) {
        return (User.ROLE_ADMIN.equals(principal.getRole())
                ? examRepository.findByIdAndInstitutionId(id, principal.getInstitutionId())
                : examRepository.findByIdAndTeacherId(id, principal.getId()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Exam not found"));
    }

    private Map<String, Object> dtoQuestion(Question q) {
        return Map.of("id", q.getId(), "text", q.getText(), "marks", q.getMarks(), "orderIndex", q.getOrderIndex(),
                "options", q.getOptions().stream().map(o -> Map.of("id", o.getId(), "text", o.getText(), "correct", o.isCorrect())).toList());
    }
}
