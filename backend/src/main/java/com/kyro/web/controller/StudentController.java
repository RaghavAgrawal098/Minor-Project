package com.kyro.web.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.kyro.model.*;
import com.kyro.repository.*;
import com.kyro.security.UserPrincipal;
import com.kyro.service.AuditService;
import com.kyro.service.ExamService;
import com.kyro.web.dto.AttemptStatusResponse;
import com.kyro.web.dto.SaveAnswerRequest;
import com.kyro.web.dto.SaveAnswerResponse;
import com.kyro.web.helper.FlashService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.OffsetDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Controller
@RequestMapping("/student")
@RequiredArgsConstructor
public class StudentController {

    private final ExaminationRepository examinationRepository;
    private final ExaminationAttemptRepository attemptRepository;
    private final QuestionRepository questionRepository;
    private final AnswerOptionRepository answerOptionRepository;
    private final StudentAnswerRepository studentAnswerRepository;
    private final ClassroomRepository classroomRepository;
    private final ClassroomMembershipRepository membershipRepository;
    private final ExamService examService;
    private final AuditService auditService;
    private final FlashService flashService;
    private final ObjectMapper objectMapper;

    private List<Long> getJoinedClassroomIds(Long studentId) {
        List<Long> ids = membershipRepository.findClassroomIdsByStudentId(studentId);
        return ids.isEmpty() ? List.of(-1L) : ids;
    }

    private Examination getVisibleExamOr404(Long examId, UserPrincipal principal) {
        List<Long> classroomIds = getJoinedClassroomIds(principal.getId());
        return examinationRepository.findVisibleExamById(examId, principal.getInstitutionId(), classroomIds)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Examination not found"));
    }

    @GetMapping("/dashboard")
    public String dashboard(@AuthenticationPrincipal UserPrincipal principal, Model model) {
        List<Long> classroomIds = getJoinedClassroomIds(principal.getId());
        List<Examination> exams = examinationRepository.findTop5VisiblePublished(
                principal.getInstitutionId(), classroomIds, PageRequest.of(0, 5));
        model.addAttribute("exams", exams);
        return "student/dashboard";
    }

    @GetMapping("/exams")
    public String examList(@AuthenticationPrincipal UserPrincipal principal, Model model) {
        List<Long> classroomIds = getJoinedClassroomIds(principal.getId());
        List<Examination> exams = examinationRepository.findVisibleExams(
                principal.getInstitutionId(), List.of(Examination.EXAM_PUBLISHED, Examination.EXAM_CLOSED), classroomIds);

        List<ExaminationAttempt> studentAttempts = attemptRepository.findByStudentId(principal.getId());
        Map<Long, ExaminationAttempt> ownAttempts = studentAttempts.stream()
                .collect(Collectors.toMap(a -> a.getExamination().getId(), a -> a, (k1, k2) -> k1));

        model.addAttribute("exams", exams);
        model.addAttribute("attempts", ownAttempts);
        return "student/exam_list";
    }

    @GetMapping("/exams/{examId}")
    public String examInstructions(@PathVariable("examId") Long examId,
                                   @AuthenticationPrincipal UserPrincipal principal,
                                   Model model) {
        Examination exam = getVisibleExamOr404(examId, principal);
        Optional<ExaminationAttempt> attemptOpt = attemptRepository.findByExaminationIdAndStudentId(exam.getId(), principal.getId());
        ExaminationAttempt attempt = attemptOpt.map(examService::ensureNotExpired).orElse(null);

        model.addAttribute("exam", exam);
        model.addAttribute("attempt", attempt);
        return "student/exam_instructions";
    }

    @PostMapping("/exams/{examId}/start")
    public String examStart(@PathVariable("examId") Long examId,
                            @AuthenticationPrincipal UserPrincipal principal,
                            HttpServletRequest request) {
        Examination exam = getVisibleExamOr404(examId, principal);
        Optional<ExaminationAttempt> existingOpt = attemptRepository.findByExaminationIdAndStudentId(exam.getId(), principal.getId());

        if (existingOpt.isPresent()) {
            ExaminationAttempt existing = examService.ensureNotExpired(existingOpt.get());
            if (ExaminationAttempt.ATTEMPT_IN_PROGRESS.equals(existing.getStatus())) {
                return "redirect:/student/exams/" + exam.getId() + "/attempt";
            }
            return "redirect:/student/exams/" + exam.getId() + "/result";
        }

        if (!exam.isOpenForAttempts()) {
            flashService.addFlash(request, "This examination is not currently open for attempts.", "error");
            return "redirect:/student/exams/" + exam.getId();
        }

        OffsetDateTime startedAt = examService.utcnow();
        ExaminationAttempt attempt = new ExaminationAttempt(
                exam, principal.getUser(), startedAt, examService.computeDeadline(exam, startedAt));

        try {
            ExaminationAttempt savedAttempt = attemptRepository.saveAndFlush(attempt);
            if (exam.getQuestions() != null) {
                for (Question q : exam.getQuestions()) {
                    studentAnswerRepository.save(new StudentAnswer(savedAttempt, q));
                }
            }
            auditService.logAction(AuditService.ATTEMPT_STARTED, principal.getId(), false,
                    exam.getInstitutionId(), "examination_attempt", savedAttempt.getId(), null);
        } catch (DataIntegrityViolationException ex) {
            return "redirect:/student/exams/" + exam.getId() + "/attempt";
        }

        return "redirect:/student/exams/" + exam.getId() + "/attempt";
    }

    @GetMapping("/exams/{examId}/attempt")
    public String examAttempt(@PathVariable("examId") Long examId,
                             @AuthenticationPrincipal UserPrincipal principal,
                             HttpServletRequest request,
                             Model model) throws Exception {
        Examination exam = getVisibleExamOr404(examId, principal);
        Optional<ExaminationAttempt> attemptOpt = attemptRepository.findByExaminationIdAndStudentId(exam.getId(), principal.getId());

        if (attemptOpt.isEmpty()) {
            flashService.addFlash(request, "Start the examination before attempting its questions.", "error");
            return "redirect:/student/exams/" + exam.getId();
        }

        ExaminationAttempt attempt = examService.ensureNotExpired(attemptOpt.get());
        if (!ExaminationAttempt.ATTEMPT_IN_PROGRESS.equals(attempt.getStatus())) {
            return "redirect:/student/exams/" + exam.getId() + "/result";
        }

        Map<Long, StudentAnswer> answersByQuestion = new HashMap<>();
        if (attempt.getAnswers() != null) {
            for (StudentAnswer a : attempt.getAnswers()) {
                answersByQuestion.put(a.getQuestion().getId(), a);
            }
        }

        List<Question> questions = exam.getQuestions() != null ? exam.getQuestions() : List.of();
        List<Long> questionIds = questions.stream().map(Question::getId).toList();

        Map<String, Object> attemptData = new LinkedHashMap<>();
        attemptData.put("examId", exam.getId());
        attemptData.put("deadlineAt", attempt.getDeadlineAt().toString());
        attemptData.put("serverTime", examService.utcnow().toString());
        attemptData.put("questionIds", questionIds);

        Map<String, String> urls = new LinkedHashMap<>();
        urls.put("answer", "/student/exams/" + exam.getId() + "/attempt/answer");
        urls.put("submit", "/student/exams/" + exam.getId() + "/attempt/submit");
        urls.put("status", "/student/exams/" + exam.getId() + "/attempt/status");
        urls.put("result", "/student/exams/" + exam.getId() + "/result");
        attemptData.put("urls", urls);

        String attemptDataJson = objectMapper.writeValueAsString(attemptData);

        model.addAttribute("exam", exam);
        model.addAttribute("attempt", attempt);
        model.addAttribute("questions", questions);
        model.addAttribute("answers_by_question", answersByQuestion);
        model.addAttribute("server_time", examService.utcnow().toString());
        model.addAttribute("attemptDataJson", attemptDataJson);

        return "student/exam_attempt";
    }

    @GetMapping("/exams/{examId}/attempt/status")
    @ResponseBody
    public ResponseEntity<?> examAttemptStatus(@PathVariable("examId") Long examId,
                                               @AuthenticationPrincipal UserPrincipal principal) {
        Examination exam = getVisibleExamOr404(examId, principal);
        Optional<ExaminationAttempt> attemptOpt = attemptRepository.findByExaminationIdAndStudentId(exam.getId(), principal.getId());

        if (attemptOpt.isEmpty()) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("error", "not_started"));
        }

        ExaminationAttempt attempt = examService.ensureNotExpired(attemptOpt.get());
        AttemptStatusResponse resp = new AttemptStatusResponse(
                attempt.getStatus(),
                attempt.getDeadlineAt().toString(),
                examService.utcnow().toString()
        );
        return ResponseEntity.ok(resp);
    }

    @PostMapping("/exams/{examId}/attempt/answer")
    @ResponseBody
    public ResponseEntity<?> examAttemptAnswer(@PathVariable("examId") Long examId,
                                               @RequestBody SaveAnswerRequest req,
                                               @AuthenticationPrincipal UserPrincipal principal) {
        Examination exam = getVisibleExamOr404(examId, principal);
        Optional<ExaminationAttempt> attemptOpt = attemptRepository.findByExaminationIdAndStudentId(exam.getId(), principal.getId());

        if (attemptOpt.isEmpty()) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("error", "not_started"));
        }

        ExaminationAttempt attempt = examService.ensureNotExpired(attemptOpt.get());
        if (!ExaminationAttempt.ATTEMPT_IN_PROGRESS.equals(attempt.getStatus())) {
            return ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(Map.of("error", "attempt_closed", "status", attempt.getStatus()));
        }

        Long qId;
        try {
            qId = req.getQuestionId() != null ? Long.valueOf(req.getQuestionId().toString()) : null;
        } catch (NumberFormatException e) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(Map.of("error", "invalid_question"));
        }

        if (qId == null) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(Map.of("error", "invalid_question"));
        }

        Long optId = null;
        if (req.getOptionId() != null) {
            try {
                optId = Long.valueOf(req.getOptionId().toString());
            } catch (NumberFormatException e) {
                return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(Map.of("error", "invalid_option"));
            }
        }

        Optional<Question> questionOpt = questionRepository.findByIdAndExaminationId(qId, exam.getId());
        if (questionOpt.isEmpty()) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(Map.of("error", "question_not_in_examination"));
        }

        AnswerOption option = null;
        if (optId != null) {
            Optional<AnswerOption> opt = answerOptionRepository.findByIdAndQuestionId(optId, qId);
            if (opt.isEmpty()) {
                return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(Map.of("error", "option_not_in_question"));
            }
            option = opt.get();
        }

        StudentAnswer answer = studentAnswerRepository.findByAttemptIdAndQuestionId(attempt.getId(), qId)
                .orElseGet(() -> new StudentAnswer(attempt, questionOpt.get()));

        answer.setSelectedOption(option);
        answer.setUpdatedAt(examService.utcnow());
        studentAnswerRepository.save(answer);

        int answeredCount = 0;
        List<StudentAnswer> answers = studentAnswerRepository.findByAttemptId(attempt.getId());
        for (StudentAnswer a : answers) {
            if (a.getSelectedOption() != null) {
                answeredCount++;
            }
        }

        return ResponseEntity.ok(new SaveAnswerResponse(true, answeredCount));
    }

    @PostMapping("/exams/{examId}/attempt/submit")
    public String examAttemptSubmit(@PathVariable("examId") Long examId,
                                    @AuthenticationPrincipal UserPrincipal principal,
                                    HttpServletRequest request) {
        Examination exam = getVisibleExamOr404(examId, principal);
        Optional<ExaminationAttempt> attemptOpt = attemptRepository.findByExaminationIdAndStudentId(exam.getId(), principal.getId());

        if (attemptOpt.isEmpty()) {
            flashService.addFlash(request, "You have not started this examination.", "error");
            return "redirect:/student/exams/" + exam.getId();
        }

        ExaminationAttempt attempt = examService.ensureNotExpired(attemptOpt.get());
        if (ExaminationAttempt.ATTEMPT_IN_PROGRESS.equals(attempt.getStatus())) {
            examService.finalizeAttempt(attempt, ExaminationAttempt.ATTEMPT_SUBMITTED, principal.getId(), false);
            flashService.addFlash(request, "Examination submitted.", "success");
        }

        return "redirect:/student/exams/" + exam.getId() + "/result";
    }

    @GetMapping("/exams/{examId}/result")
    public String examResult(@PathVariable("examId") Long examId,
                            @AuthenticationPrincipal UserPrincipal principal,
                            Model model) {
        Examination exam = getVisibleExamOr404(examId, principal);
        Optional<ExaminationAttempt> attemptOpt = attemptRepository.findByExaminationIdAndStudentId(exam.getId(), principal.getId());

        if (attemptOpt.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Attempt not found");
        }

        ExaminationAttempt attempt = examService.ensureNotExpired(attemptOpt.get());
        if (ExaminationAttempt.ATTEMPT_IN_PROGRESS.equals(attempt.getStatus())) {
            return "redirect:/student/exams/" + exam.getId() + "/attempt";
        }

        boolean visible = exam.resultsVisibleToStudents();
        List<Map.Entry<Question, StudentAnswer>> review = null;
        if (visible) {
            review = new ArrayList<>();
            Map<Long, StudentAnswer> answersByQuestion = new HashMap<>();
            if (attempt.getAnswers() != null) {
                for (StudentAnswer a : attempt.getAnswers()) {
                    answersByQuestion.put(a.getQuestion().getId(), a);
                }
            }
            if (exam.getQuestions() != null) {
                for (Question q : exam.getQuestions()) {
                    review.add(Map.entry(q, answersByQuestion.getOrDefault(q.getId(), new StudentAnswer(attempt, q))));
                }
            }
        }

        model.addAttribute("exam", exam);
        model.addAttribute("attempt", attempt);
        model.addAttribute("visible", visible);
        model.addAttribute("review", review);

        return "student/exam_result";
    }

    @GetMapping("/classrooms")
    public String classroomList(@AuthenticationPrincipal UserPrincipal principal, Model model) {
        List<ClassroomMembership> memberships = membershipRepository.findByStudentId(principal.getId());
        memberships.sort(Comparator.comparing(m -> m.getClassroom().getName()));
        model.addAttribute("memberships", memberships);
        return "student/classroom_list";
    }

    @GetMapping("/classrooms/join/{code}")
    public String showClassroomJoin(@PathVariable("code") String code,
                                    @AuthenticationPrincipal UserPrincipal principal,
                                    HttpServletRequest request,
                                    Model model) {
        String normalizedCode = code.trim().toUpperCase();
        Optional<Classroom> classroomOpt = classroomRepository.findByJoinCodeAndActiveTrue(normalizedCode);

        if (classroomOpt.isEmpty() || !classroomOpt.get().getInstitutionId().equals(principal.getInstitutionId())) {
            flashService.addFlash(request, "That join code is invalid or has expired.", "error");
            return "redirect:/student/classrooms";
        }

        Classroom classroom = classroomOpt.get();
        if (membershipRepository.findByClassroomIdAndStudentId(classroom.getId(), principal.getId()).isPresent()) {
            flashService.addFlash(request, "You're already a member of " + classroom.getName() + ".", "success");
            return "redirect:/student/classrooms";
        }

        model.addAttribute("classroom", classroom);
        return "student/classroom_join";
    }

    @PostMapping("/classrooms/join/{code}")
    public String handleClassroomJoin(@PathVariable("code") String code,
                                      @AuthenticationPrincipal UserPrincipal principal,
                                      HttpServletRequest request) {
        String normalizedCode = code.trim().toUpperCase();
        Optional<Classroom> classroomOpt = classroomRepository.findByJoinCodeAndActiveTrue(normalizedCode);

        if (classroomOpt.isEmpty() || !classroomOpt.get().getInstitutionId().equals(principal.getInstitutionId())) {
            flashService.addFlash(request, "That join code is invalid or has expired.", "error");
            return "redirect:/student/classrooms";
        }

        Classroom classroom = classroomOpt.get();
        if (membershipRepository.findByClassroomIdAndStudentId(classroom.getId(), principal.getId()).isPresent()) {
            flashService.addFlash(request, "You're already a member of " + classroom.getName() + ".", "success");
            return "redirect:/student/classrooms";
        }

        ClassroomMembership membership = new ClassroomMembership(classroom, principal.getUser(), ClassroomMembership.ADDED_BY_JOIN_CODE);
        try {
            membershipRepository.saveAndFlush(membership);
            auditService.logAction(AuditService.CLASSROOM_JOINED, principal.getId(), false,
                    classroom.getInstitutionId(), "classroom", classroom.getId(), null);
        } catch (DataIntegrityViolationException e) {
            flashService.addFlash(request, "You're already a member of " + classroom.getName() + ".", "success");
            return "redirect:/student/classrooms";
        }

        flashService.addFlash(request, "You joined " + classroom.getName() + ".", "success");
        return "redirect:/student/classrooms";
    }
}
