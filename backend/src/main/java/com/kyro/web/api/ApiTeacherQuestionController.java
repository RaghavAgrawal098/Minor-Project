package com.kyro.web.api;

import com.kyro.model.*;
import com.kyro.repository.*;
import com.kyro.security.UserPrincipal;
import com.kyro.service.AuditService;
import com.kyro.service.ExamService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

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
        if (req.text() == null || req.text().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Question text is required.");
        }
        if (req.marks() == null || req.marks().compareTo(BigDecimal.ZERO) <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Marks must be greater than zero.");
        }
        if (req.options() == null || req.options().size() < 2 || req.options().size() > 6) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Between 2 and 6 options required.");
        }
        long blankOptions = req.options().stream().filter(o -> o.text() == null || o.text().isBlank()).count();
        if (blankOptions > 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Option text cannot be blank.");
        }
        long correctCount = req.options().stream().filter(OptionDto::correct).count();
        if (correctCount != 1) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Exactly one option must be marked correct.");
        }

        int nextOrder = questionRepository.findByExaminationIdOrderByOrderIndexAsc(exam.getId()).size();
        Question q = new Question();
        q.setExamination(exam);
        q.setText(req.text().trim());
        q.setMarks(req.marks());
        q.setOrderIndex(nextOrder);

        for (int i = 0; i < req.options().size(); i++) {
            OptionDto o = req.options().get(i);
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

        auditService.logAction(AuditService.QUESTION_CREATED, principal.getId(), false, exam.getInstitutionId(), "question", saved.getId(), null);
        return ResponseEntity.status(HttpStatus.CREATED).body(dtoQuestion(saved));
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
