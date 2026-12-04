package com.kyro.web.api;

import com.kyro.model.*;
import com.kyro.repository.*;
import com.kyro.security.UserPrincipal;
import com.kyro.service.AuditService;
import com.kyro.service.ClassroomService;
import com.kyro.service.ExamService;
import com.kyro.web.dto.SaveAnswerRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.OffsetDateTime;
import java.util.*;

@RestController
@RequestMapping("/api/student")
@RequiredArgsConstructor
public class ApiStudentController {

    private final ExaminationRepository examRepository;
    private final ExaminationAttemptRepository attemptRepository;
    private final StudentAnswerRepository answerRepository;
    private final AnswerOptionRepository answerOptionRepository;
    private final ClassroomService classroomService;
    private final ExamService examService;
    private final AuditService auditService;

    @GetMapping("/exams")
    public ResponseEntity<?> listExams(@AuthenticationPrincipal UserPrincipal principal) {
        Set<Long> ids = classroomService.getEnrolledClassroomIds(principal.getId());
        Collection<Long> classroomIds = ids.isEmpty() ? Set.of(-1L) : ids;
        List<Examination> exams = examRepository.findVisibleForStudent(principal.getInstitutionId(), classroomIds);
        Map<Long, ExaminationAttempt> attemptsByExam = new HashMap<>();
        for (Examination e : exams) {
            attemptRepository.findByExaminationIdAndStudentId(e.getId(), principal.getId())
                    .ifPresent(a -> attemptsByExam.put(e.getId(), a));
        }
        return ResponseEntity.ok(exams.stream().map(e -> {
            Map<String, Object> dto = new HashMap<>(dtoExam(e));
            ExaminationAttempt attempt = attemptsByExam.get(e.getId());
            dto.put("attemptStatus", attempt != null ? attempt.getStatus() : null);
            dto.put("open", e.isOpenForAttempts());
            return dto;
        }).toList());
    }

    @GetMapping("/exams/{id}")
    public ResponseEntity<?> examDetail(@PathVariable Long id, @AuthenticationPrincipal UserPrincipal principal) {
        Examination exam = getVisibleExamOr404(id, principal);
        Optional<ExaminationAttempt> attemptOpt = attemptRepository.findByExaminationIdAndStudentId(id, principal.getId());
        attemptOpt = attemptOpt.map(examService::ensureNotExpired);

        Map<String, Object> res = new HashMap<>(dtoExam(exam));
        res.put("attempt", attemptOpt.map(this::dtoAttempt).orElse(null));

        int questionCount = exam.getQuestions() != null ? exam.getQuestions().size() : 0;
        res.put("questionsCount", questionCount);

        boolean inProgress = attemptOpt.isPresent() && ExaminationAttempt.ATTEMPT_IN_PROGRESS.equals(attemptOpt.get().getStatus());

        List<Map<String, Object>> questions = new ArrayList<>();
        if (inProgress && exam.getQuestions() != null) {
            for (Question q : exam.getQuestions()) {
                Map<String, Object> qd = new HashMap<>();
                qd.put("id", q.getId());
                qd.put("text", q.getText());
                qd.put("marks", q.getMarks());
                qd.put("options", q.getOptions() != null
                        ? q.getOptions().stream().map(o -> Map.of("id", (Object) o.getId(), "text", (Object) o.getText())).toList()
                        : List.of());
                questions.add(qd);
            }
        }
        res.put("questions", questions);

        if (inProgress) {
            Map<Long, Long> answers = new HashMap<>();
            for (StudentAnswer a : attemptOpt.get().getAnswers()) {
                if (a.getSelectedOption() != null) {
                    answers.put(a.getQuestion().getId(), a.getSelectedOption().getId());
                }
            }
            res.put("answers", answers);
        }

        return ResponseEntity.ok(res);
    }

    @PostMapping("/exams/{id}/start")
    public ResponseEntity<?> startExam(@PathVariable Long id, @AuthenticationPrincipal UserPrincipal principal) {
        Examination exam = getVisibleExamOr404(id, principal);
        Optional<ExaminationAttempt> existing = attemptRepository.findByExaminationIdAndStudentId(id, principal.getId());
        if (existing.isPresent()) {
            ExaminationAttempt attempt = examService.ensureNotExpired(existing.get());
            if (!ExaminationAttempt.ATTEMPT_IN_PROGRESS.equals(attempt.getStatus())) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Attempt already finished.");
            }
            return ResponseEntity.ok(dtoAttempt(attempt));
        }
        if (!exam.isOpenForAttempts()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Exam is not open for attempts.");

        OffsetDateTime now = examService.utcnow();
        OffsetDateTime deadline = examService.computeDeadline(exam, now);
        ExaminationAttempt attempt = new ExaminationAttempt();
        attempt.setExamination(exam);
        attempt.setStudent(principal.getUser());
        attempt.setStartedAt(now);
        attempt.setDeadlineAt(deadline);
        attempt.setStatus(ExaminationAttempt.ATTEMPT_IN_PROGRESS);
        ExaminationAttempt saved = attemptRepository.saveAndFlush(attempt);
        if (exam.getQuestions() != null) {
            for (Question q : exam.getQuestions()) answerRepository.save(new StudentAnswer(saved, q));
        }
        auditService.logAction(AuditService.ATTEMPT_STARTED, principal.getId(), false, exam.getInstitutionId(), "examination_attempt", saved.getId(), null);
        return ResponseEntity.status(HttpStatus.CREATED).body(dtoAttempt(saved));
    }

    @PostMapping("/exams/{id}/attempt/answer")
    public ResponseEntity<?> saveAnswer(@PathVariable Long id, @Valid @RequestBody SaveAnswerRequest req, @AuthenticationPrincipal UserPrincipal principal) {
        ExaminationAttempt attempt = getInProgressAttempt(id, principal.getId());
        Long questionId = req.getParsedQuestionId();
        if (questionId == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "question_id is required");
        StudentAnswer answer = answerRepository.findByAttemptIdAndQuestionId(attempt.getId(), questionId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Question not in attempt"));
        Long optId = req.getParsedOptionId();
        if (optId != null) {
            AnswerOption opt = answerOptionRepository.findByIdAndQuestionId(optId, questionId)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Option does not belong to this question"));
            answer.setSelectedOption(opt);
        } else {
            answer.setSelectedOption(null);
        }
        answerRepository.save(answer);
        return ResponseEntity.ok(Map.of("status", "saved", "savedOptionId", optId != null ? optId : ""));
    }

    @PostMapping("/exams/{id}/attempt/submit")
    public ResponseEntity<?> submitAttempt(@PathVariable Long id, @AuthenticationPrincipal UserPrincipal principal) {
        ExaminationAttempt attempt = attemptRepository.findByExaminationIdAndStudentId(id, principal.getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Attempt not found"));
        attempt = examService.ensureNotExpired(attempt);
        if (attempt.isFinal()) {
            // Idempotent: submitting an already-finalized attempt just returns its current state.
            return ResponseEntity.ok(dtoAttempt(attempt));
        }
        ExaminationAttempt finalized = examService.finalizeAttempt(attempt, ExaminationAttempt.ATTEMPT_SUBMITTED, principal.getId(), false);
        return ResponseEntity.ok(dtoAttempt(finalized));
    }

    @GetMapping("/exams/{id}/attempt/status")
    public ResponseEntity<?> attemptStatus(@PathVariable Long id, @AuthenticationPrincipal UserPrincipal principal) {
        getVisibleExamOr404(id, principal);
        ExaminationAttempt attempt = attemptRepository.findByExaminationIdAndStudentId(id, principal.getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Attempt not found"));
        attempt = examService.ensureNotExpired(attempt);
        long answeredCount = attempt.getAnswers() != null
                ? attempt.getAnswers().stream().filter(a -> a.getSelectedOption() != null).count()
                : 0;
        Map<String, Object> out = new HashMap<>();
        out.put("status", attempt.getStatus());
        out.put("deadlineAt", attempt.getDeadlineAt().toString());
        out.put("serverTime", examService.utcnow().toString());
        out.put("answeredCount", answeredCount);
        return ResponseEntity.ok(out);
    }

    @GetMapping("/exams/{id}/result")
    public ResponseEntity<?> examResult(@PathVariable Long id, @AuthenticationPrincipal UserPrincipal principal) {
        Examination exam = getVisibleExamOr404(id, principal);
        ExaminationAttempt attempt = attemptRepository.findByExaminationIdAndStudentId(id, principal.getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Attempt not found"));
        attempt = examService.ensureNotExpired(attempt);
        boolean visible = exam.resultsVisibleToStudents();
        Map<String, Object> out = new HashMap<>();
        out.put("visible", visible);
        out.put("attempt", dtoAttempt(attempt, visible));
        return ResponseEntity.ok(out);
    }

    @GetMapping("/classrooms")
    public ResponseEntity<?> listClassrooms(@AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(classroomService.getStudentMemberships(principal.getId()).stream().map(m -> Map.of(
                "classroomId", m.getClassroom().getId(), "name", m.getClassroom().getName(),
                "subject", m.getClassroom().getSubject() != null ? m.getClassroom().getSubject() : "",
                "teacher", m.getClassroom().getTeacher().getName(), "joinedAt", m.getJoinedAt().toString()
        )).toList());
    }

    @PostMapping("/classrooms/join/{code}")
    public ResponseEntity<?> joinClassroom(@PathVariable String code, @AuthenticationPrincipal UserPrincipal principal) {
        Classroom c = classroomService.joinByCode(code.trim().toUpperCase(), principal.getUser());
        return ResponseEntity.ok(Map.of("joined", true, "classroomId", c.getId(), "classroomName", c.getName()));
    }

    private Examination getVisibleExamOr404(Long id, UserPrincipal principal) {
        Set<Long> ids = classroomService.getEnrolledClassroomIds(principal.getId());
        Collection<Long> classroomIds = ids.isEmpty() ? Set.of(-1L) : ids;
        return examRepository.findVisibleExamById(id, principal.getInstitutionId(), classroomIds)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Exam not found"));
    }

    private ExaminationAttempt getInProgressAttempt(Long examId, Long studentId) {
        ExaminationAttempt attempt = attemptRepository.findByExaminationIdAndStudentId(examId, studentId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Attempt not found"));
        attempt = examService.ensureNotExpired(attempt);
        if (!ExaminationAttempt.ATTEMPT_IN_PROGRESS.equals(attempt.getStatus())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Attempt not in progress");
        }
        return attempt;
    }

    private Map<String, Object> dtoExam(Examination e) {
        Map<String, Object> dto = new HashMap<>();
        dto.put("id", e.getId());
        dto.put("title", e.getTitle());
        dto.put("subject", e.getSubject() != null ? e.getSubject() : "");
        dto.put("durationMinutes", e.getDurationMinutes());
        dto.put("status", e.getStatus());
        dto.put("maxMarks", e.getMaxMarks());
        dto.put("passingMarks", e.getPassingMarks());
        dto.put("startsAt", e.getStartsAt().toString());
        dto.put("endsAt", e.getEndsAt().toString());
        return dto;
    }

    private Map<String, Object> dtoAttempt(ExaminationAttempt a) {
        return dtoAttempt(a, a.getExamination().resultsVisibleToStudents());
    }

    private Map<String, Object> dtoAttempt(ExaminationAttempt a, boolean scoreVisible) {
        Map<String, Object> dto = new HashMap<>();
        dto.put("id", a.getId());
        dto.put("status", a.getStatus());
        dto.put("startedAt", a.getStartedAt().toString());
        dto.put("deadlineAt", a.getDeadlineAt().toString());
        dto.put("serverTime", examService.utcnow().toString());
        if (scoreVisible) {
            dto.put("score", a.getScore() != null ? a.getScore() : 0);
            dto.put("percentage", a.getPercentage() != null ? a.getPercentage() : 0);
            dto.put("passed", a.getPassed() != null ? a.getPassed() : false);
        }
        return dto;
    }
}
