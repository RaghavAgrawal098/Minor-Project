package com.kyro.web.controller;

import com.kyro.model.*;
import com.kyro.repository.*;
import com.kyro.security.UserPrincipal;
import com.kyro.service.AuditService;
import com.kyro.service.ClassroomService;
import com.kyro.service.ExamService;
import com.kyro.web.dto.*;
import com.kyro.web.helper.FlashService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.InputStream;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.*;

@Controller
@RequestMapping("/teacher")
@RequiredArgsConstructor
public class TeacherController {

    private final ExaminationRepository examinationRepository;
    private final ExaminationAttemptRepository attemptRepository;
    private final QuestionRepository questionRepository;
    private final AnswerOptionRepository answerOptionRepository;
    private final ClassroomRepository classroomRepository;
    private final ClassroomMembershipRepository membershipRepository;
    private final UserRepository userRepository;
    private final ExamService examService;
    private final ClassroomService classroomService;
    private final AuditService auditService;
    private final FlashService flashService;

    public static final int EXAMS_PER_PAGE = 20;
    public static final int RESULTS_PER_PAGE = 30;

    public static OffsetDateTime parseDateTimeLocal(String value) {
        if (value == null || value.isBlank()) return null;
        String str = value.trim();
        for (String pattern : List.of("yyyy-MM-dd'T'HH:mm:ss", "yyyy-MM-dd'T'HH:mm")) {
            try {
                LocalDateTime ldt = LocalDateTime.parse(str, DateTimeFormatter.ofPattern(pattern));
                return ldt.atOffset(ZoneOffset.UTC);
            } catch (Exception ignored) {}
        }
        return null;
    }

    public static String toDateTimeLocal(OffsetDateTime odt) {
        if (odt == null) return "";
        return odt.withOffsetSameInstant(ZoneOffset.UTC).format(DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm"));
    }

    private Examination getOwnedExamOr404(Long examId, UserPrincipal principal) {
        Optional<Examination> examOpt = principal.getRole().equals(User.ROLE_ADMIN)
                ? examinationRepository.findByIdAndInstitutionId(examId, principal.getInstitutionId())
                : examinationRepository.findByIdAndTeacherId(examId, principal.getId());
        return examOpt.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Examination not found"));
    }

    private Classroom getManagedClassroomOr404(Long classroomId, UserPrincipal principal) {
        Optional<Classroom> classroomOpt = classroomRepository.findById(classroomId);
        if (classroomOpt.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Classroom not found");
        }
        Classroom classroom = classroomOpt.get();
        if (principal.getRole().equals(User.ROLE_ADMIN)) {
            if (!classroom.getInstitutionId().equals(principal.getInstitutionId())) {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Classroom not found");
            }
        } else {
            if (!classroom.getTeacher().getId().equals(principal.getId())) {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Classroom not found");
            }
        }
        return classroom;
    }

    private List<Map.Entry<Long, String>> getClassroomChoices(Long teacherId, UserPrincipal principal) {
        List<Classroom> classrooms = principal.getRole().equals(User.ROLE_ADMIN)
                ? classroomRepository.findByInstitutionIdOrderByNameAsc(principal.getInstitutionId())
                : classroomRepository.findByTeacherIdOrderByNameAsc(teacherId);

        List<Map.Entry<Long, String>> choices = new ArrayList<>();
        choices.add(Map.entry(0L, "No classroom (visible to the whole institution)"));
        for (Classroom c : classrooms) {
            choices.add(Map.entry(c.getId(), c.getName() + " (" + c.getJoinCode() + ")"));
        }
        return choices;
    }

    @GetMapping("/dashboard")
    public String dashboard(@AuthenticationPrincipal UserPrincipal principal, Model model) {
        List<Examination> exams = principal.getRole().equals(User.ROLE_ADMIN)
                ? examinationRepository.findTop5ByInstitutionIdOrderByCreatedAtDesc(principal.getInstitutionId())
                : examinationRepository.findTop5ByTeacherIdOrderByCreatedAtDesc(principal.getId());
        model.addAttribute("exams", exams);
        return "teacher/dashboard";
    }

    @GetMapping("/exams")
    public String examList(@RequestParam(value = "page", defaultValue = "1") int page,
                           @AuthenticationPrincipal UserPrincipal principal,
                           Model model) {
        int pageIndex = Math.max(0, page - 1);
        Page<Examination> springPage = principal.getRole().equals(User.ROLE_ADMIN)
                ? examinationRepository.findByInstitutionIdOrderByCreatedAtDesc(principal.getInstitutionId(), PageRequest.of(pageIndex, EXAMS_PER_PAGE))
                : examinationRepository.findByTeacherIdOrderByCreatedAtDesc(principal.getId(), PageRequest.of(pageIndex, EXAMS_PER_PAGE));

        Pagination<Examination> pagination = new Pagination<>(springPage);
        model.addAttribute("exams", springPage.getContent());
        model.addAttribute("pagination", pagination);
        return "teacher/exam_list";
    }

    @GetMapping("/exams/new")
    public String showExamNew(@AuthenticationPrincipal UserPrincipal principal, Model model) {
        ExaminationForm form = new ExaminationForm();
        model.addAttribute("form", form);
        model.addAttribute("exam", null);
        model.addAttribute("classroom_choices", getClassroomChoices(principal.getId(), principal));
        return "teacher/exam_form";
    }

    @PostMapping("/exams/new")
    public String handleExamNew(@ModelAttribute("form") @Valid ExaminationForm form,
                                BindingResult bindingResult,
                                @AuthenticationPrincipal UserPrincipal principal,
                                HttpServletRequest request,
                                Model model) {
        OffsetDateTime startsAt = parseDateTimeLocal(form.getStartsAt());
        OffsetDateTime endsAt = parseDateTimeLocal(form.getEndsAt());
        List<String> errors = examService.validateExaminationSchedule(startsAt, endsAt, form.getDurationMinutes());

        if (bindingResult.hasErrors() || !errors.isEmpty()) {
            for (String e : errors) {
                flashService.addFlash(request, e, "error");
            }
            model.addAttribute("exam", null);
            model.addAttribute("classroom_choices", getClassroomChoices(principal.getId(), principal));
            return "teacher/exam_form";
        }

        Classroom classroom = null;
        if (form.getClassroomId() != null && form.getClassroomId() > 0) {
            classroom = classroomRepository.findById(form.getClassroomId()).orElse(null);
        }

        Examination exam = new Examination();
        exam.setTeacher(principal.getUser());
        exam.setInstitutionId(principal.getInstitutionId());
        exam.setClassroom(classroom);
        exam.setTitle(form.getTitle().trim());
        exam.setDescription(form.getDescription() != null && !form.getDescription().isBlank() ? form.getDescription().trim() : null);
        exam.setSubject(form.getSubject() != null && !form.getSubject().isBlank() ? form.getSubject().trim() : null);
        exam.setStartsAt(startsAt);
        exam.setEndsAt(endsAt);
        exam.setDurationMinutes(form.getDurationMinutes());
        exam.setPassingMarks(form.getPassingMarks() != null ? form.getPassingMarks() : BigDecimal.ZERO);
        exam.setNegativeMarkingEnabled(form.isNegativeMarkingEnabled());
        exam.setNegativeMarkValue(form.getNegativeMarkValue() != null ? form.getNegativeMarkValue() : BigDecimal.ZERO);
        exam.setResultVisibility(form.getResultVisibility());
        exam.setStatus(Examination.EXAM_DRAFT);
        exam.setMaxMarks(BigDecimal.ZERO);

        Examination saved = examinationRepository.saveAndFlush(exam);
        auditService.logAction(AuditService.EXAM_CREATED, principal.getId(), false,
                principal.getInstitutionId(), "examination", saved.getId(), null);

        flashService.addFlash(request, "Examination created as a draft. Add questions before publishing.", "success");
        return "redirect:/teacher/exams/" + saved.getId();
    }

    @GetMapping("/exams/{examId}")
    public String examDetail(@PathVariable("examId") Long examId,
                             @AuthenticationPrincipal UserPrincipal principal,
                             Model model) {
        Examination exam = getOwnedExamOr404(examId, principal);
        List<ExaminationAttempt> attempts = attemptRepository.findByExaminationId(exam.getId());
        int attemptCount = attempts.size();
        long submittedCount = attempts.stream().filter(ExaminationAttempt::isFinal).count();

        model.addAttribute("exam", exam);
        model.addAttribute("attempt_count", attemptCount);
        model.addAttribute("submitted_count", submittedCount);
        return "teacher/exam_detail";
    }

    @GetMapping("/exams/{examId}/edit")
    public String showExamEdit(@PathVariable("examId") Long examId,
                               @AuthenticationPrincipal UserPrincipal principal,
                               HttpServletRequest request,
                               Model model) {
        Examination exam = getOwnedExamOr404(examId, principal);
        if (!exam.isDraft()) {
            flashService.addFlash(request, "Only draft examinations can be edited.", "error");
            return "redirect:/teacher/exams/" + exam.getId();
        }

        ExaminationForm form = new ExaminationForm();
        form.setTitle(exam.getTitle());
        form.setDescription(exam.getDescription());
        form.setSubject(exam.getSubject());
        form.setClassroomId(exam.getClassroom() != null ? exam.getClassroom().getId() : 0L);
        form.setStartsAt(toDateTimeLocal(exam.getStartsAt()));
        form.setEndsAt(toDateTimeLocal(exam.getEndsAt()));
        form.setDurationMinutes(exam.getDurationMinutes());
        form.setPassingMarks(exam.getPassingMarks());
        form.setNegativeMarkingEnabled(exam.isNegativeMarkingEnabled());
        form.setNegativeMarkValue(exam.getNegativeMarkValue());
        form.setResultVisibility(exam.getResultVisibility());

        model.addAttribute("form", form);
        model.addAttribute("exam", exam);
        model.addAttribute("classroom_choices", getClassroomChoices(exam.getTeacher().getId(), principal));
        return "teacher/exam_form";
    }

    @PostMapping("/exams/{examId}/edit")
    public String handleExamEdit(@PathVariable("examId") Long examId,
                                 @ModelAttribute("form") @Valid ExaminationForm form,
                                 BindingResult bindingResult,
                                 @AuthenticationPrincipal UserPrincipal principal,
                                 HttpServletRequest request,
                                 Model model) {
        Examination exam = getOwnedExamOr404(examId, principal);
        if (!exam.isDraft()) {
            flashService.addFlash(request, "Only draft examinations can be edited.", "error");
            return "redirect:/teacher/exams/" + exam.getId();
        }

        OffsetDateTime startsAt = parseDateTimeLocal(form.getStartsAt());
        OffsetDateTime endsAt = parseDateTimeLocal(form.getEndsAt());
        List<String> errors = examService.validateExaminationSchedule(startsAt, endsAt, form.getDurationMinutes());

        if (bindingResult.hasErrors() || !errors.isEmpty()) {
            for (String e : errors) {
                flashService.addFlash(request, e, "error");
            }
            model.addAttribute("exam", exam);
            model.addAttribute("classroom_choices", getClassroomChoices(exam.getTeacher().getId(), principal));
            return "teacher/exam_form";
        }

        Classroom classroom = null;
        if (form.getClassroomId() != null && form.getClassroomId() > 0) {
            classroom = classroomRepository.findById(form.getClassroomId()).orElse(null);
        }

        exam.setTitle(form.getTitle().trim());
        exam.setDescription(form.getDescription() != null && !form.getDescription().isBlank() ? form.getDescription().trim() : null);
        exam.setSubject(form.getSubject() != null && !form.getSubject().isBlank() ? form.getSubject().trim() : null);
        exam.setClassroom(classroom);
        exam.setStartsAt(startsAt);
        exam.setEndsAt(endsAt);
        exam.setDurationMinutes(form.getDurationMinutes());
        exam.setPassingMarks(form.getPassingMarks() != null ? form.getPassingMarks() : BigDecimal.ZERO);
        exam.setNegativeMarkingEnabled(form.isNegativeMarkingEnabled());
        exam.setNegativeMarkValue(form.getNegativeMarkValue() != null ? form.getNegativeMarkValue() : BigDecimal.ZERO);
        exam.setResultVisibility(form.getResultVisibility());
        exam.setUpdatedAt(examService.utcnow());

        examinationRepository.save(exam);
        auditService.logAction(AuditService.EXAM_UPDATED, principal.getId(), false,
                principal.getInstitutionId(), "examination", exam.getId(), null);

        flashService.addFlash(request, "Examination updated.", "success");
        return "redirect:/teacher/exams/" + exam.getId();
    }

    @PostMapping("/exams/{examId}/publish")
    public String handleExamPublish(@PathVariable("examId") Long examId,
                                    @AuthenticationPrincipal UserPrincipal principal,
                                    HttpServletRequest request) {
        Examination exam = getOwnedExamOr404(examId, principal);
        if (!exam.isDraft()) {
            flashService.addFlash(request, "Only draft examinations can be published.", "error");
            return "redirect:/teacher/exams/" + exam.getId();
        }

        examService.recomputeMaxMarks(exam);
        List<String> errors = examService.validateForPublication(exam);
        if (!errors.isEmpty()) {
            for (String e : errors) {
                flashService.addFlash(request, e, "error");
            }
            return "redirect:/teacher/exams/" + exam.getId();
        }

        exam.setStatus(Examination.EXAM_PUBLISHED);
        exam.setPublishedAt(examService.utcnow());
        examinationRepository.save(exam);

        auditService.logAction(AuditService.EXAM_PUBLISHED, principal.getId(), false,
                principal.getInstitutionId(), "examination", exam.getId(), null);

        flashService.addFlash(request, "Examination published. Students can now see and attempt it within its window.", "success");
        if (exam.getClassroom() != null && exam.getClassroom().getStudentCount() == 0) {
            flashService.addFlash(request, "\"" + exam.getClassroom().getName() + "\" has no students yet, so nobody can attempt this exam until someone joins the classroom.", "warning");
        }

        return "redirect:/teacher/exams/" + exam.getId();
    }

    @PostMapping("/exams/{examId}/close")
    public String handleExamClose(@PathVariable("examId") Long examId,
                                  @AuthenticationPrincipal UserPrincipal principal,
                                  HttpServletRequest request) {
        Examination exam = getOwnedExamOr404(examId, principal);
        if (!exam.isPublished()) {
            flashService.addFlash(request, "Only published examinations can be closed.", "error");
            return "redirect:/teacher/exams/" + exam.getId();
        }

        exam.setStatus(Examination.EXAM_CLOSED);
        exam.setClosedAt(examService.utcnow());
        examinationRepository.save(exam);

        auditService.logAction(AuditService.EXAM_CLOSED, principal.getId(), false,
                principal.getInstitutionId(), "examination", exam.getId(), null);

        flashService.addFlash(request, "Examination closed. No new attempts can be started.", "success");
        return "redirect:/teacher/exams/" + exam.getId();
    }

    @PostMapping("/exams/{examId}/release-results")
    public String handleReleaseResults(@PathVariable("examId") Long examId,
                                       @AuthenticationPrincipal UserPrincipal principal,
                                       HttpServletRequest request) {
        Examination exam = getOwnedExamOr404(examId, principal);
        if (!Examination.RESULT_MANUAL.equals(exam.getResultVisibility())) {
            flashService.addFlash(request, "This examination does not use manual result release.", "error");
            return "redirect:/teacher/exams/" + exam.getId();
        }

        exam.setResultsReleased(true);
        examinationRepository.save(exam);

        auditService.logAction(AuditService.EXAM_RESULTS_RELEASED, principal.getId(), false,
                principal.getInstitutionId(), "examination", exam.getId(), null);

        flashService.addFlash(request, "Results released to students.", "success");
        return "redirect:/teacher/exams/" + exam.getId();
    }

    public record ParsedOptions(List<AnswerOption> options, String error) {}

    private ParsedOptions parseOptionsFromRequest(HttpServletRequest request, Question question) {
        String[] texts = request.getParameterValues("option_text");
        String correctOptionStr = request.getParameter("correct_option");
        int correctIndex = -1;
        try {
            if (correctOptionStr != null) {
                correctIndex = Integer.parseInt(correctOptionStr);
            }
        } catch (NumberFormatException ignored) {}

        if (texts == null) {
            return new ParsedOptions(null, "Provide at least two answer options.");
        }

        List<String> cleaned = new ArrayList<>();
        for (String t : texts) {
            cleaned.add(t != null ? t.trim() : "");
        }

        List<Map.Entry<Integer, String>> nonEmpty = new ArrayList<>();
        for (int i = 0; i < cleaned.size(); i++) {
            if (!cleaned.get(i).isEmpty()) {
                nonEmpty.add(Map.entry(i, cleaned.get(i)));
            }
        }

        if (nonEmpty.size() < 2) {
            return new ParsedOptions(null, "Provide at least two answer options.");
        }
        if (nonEmpty.size() > 6) {
            return new ParsedOptions(null, "A question may have at most six answer options.");
        }
        if (correctIndex < 0 || correctIndex >= cleaned.size() || cleaned.get(correctIndex).isEmpty()) {
            return new ParsedOptions(null, "Select which option is correct.");
        }

        List<AnswerOption> options = new ArrayList<>();
        int order = 0;
        int correctCount = 0;
        for (Map.Entry<Integer, String> entry : nonEmpty) {
            boolean isCorrect = (entry.getKey() == correctIndex);
            if (isCorrect) correctCount++;
            options.add(new AnswerOption(question, entry.getValue(), isCorrect, order++));
        }

        if (correctCount != 1) {
            return new ParsedOptions(null, "Exactly one option must be marked correct.");
        }

        return new ParsedOptions(options, null);
    }

    @GetMapping("/exams/{examId}/questions/new")
    public String showQuestionNew(@PathVariable("examId") Long examId,
                                  @AuthenticationPrincipal UserPrincipal principal,
                                  HttpServletRequest request,
                                  Model model) {
        Examination exam = getOwnedExamOr404(examId, principal);
        if (!exam.isDraft()) {
            flashService.addFlash(request, "Questions can only be added while the examination is a draft.", "error");
            return "redirect:/teacher/exams/" + exam.getId();
        }

        model.addAttribute("form", new QuestionForm());
        model.addAttribute("exam", exam);
        model.addAttribute("question", null);
        return "teacher/question_form";
    }

    @PostMapping("/exams/{examId}/questions/new")
    public String handleQuestionNew(@PathVariable("examId") Long examId,
                                    @ModelAttribute("form") @Valid QuestionForm form,
                                    BindingResult bindingResult,
                                    @AuthenticationPrincipal UserPrincipal principal,
                                    HttpServletRequest request,
                                    Model model) {
        Examination exam = getOwnedExamOr404(examId, principal);
        if (!exam.isDraft()) {
            flashService.addFlash(request, "Questions can only be added while the examination is a draft.", "error");
            return "redirect:/teacher/exams/" + exam.getId();
        }

        ParsedOptions parsed = parseOptionsFromRequest(request, null);
        if (bindingResult.hasErrors() || parsed.error() != null) {
            if (parsed.error() != null) {
                flashService.addFlash(request, parsed.error(), "error");
            }
            model.addAttribute("exam", exam);
            model.addAttribute("question", null);
            return "teacher/question_form";
        }

        long count = questionRepository.countByExaminationId(exam.getId());
        Question question = new Question(exam, form.getText().trim(), form.getMarks(), (int) count);
        Question savedQ = questionRepository.saveAndFlush(question);

        for (AnswerOption opt : parsed.options()) {
            opt.setQuestion(savedQ);
            answerOptionRepository.save(opt);
        }

        examService.recomputeMaxMarks(exam);
        examinationRepository.save(exam);

        auditService.logAction(AuditService.QUESTION_CREATED, principal.getId(), false,
                principal.getInstitutionId(), "question", savedQ.getId(), null);

        flashService.addFlash(request, "Question added.", "success");
        return "redirect:/teacher/exams/" + exam.getId();
    }

    @GetMapping("/exams/{examId}/questions/{questionId}/edit")
    public String showQuestionEdit(@PathVariable("examId") Long examId,
                                   @PathVariable("questionId") Long questionId,
                                   @AuthenticationPrincipal UserPrincipal principal,
                                   HttpServletRequest request,
                                   Model model) {
        Examination exam = getOwnedExamOr404(examId, principal);
        Question question = questionRepository.findByIdAndExaminationId(questionId, exam.getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Question not found"));

        if (!exam.isDraft()) {
            flashService.addFlash(request, "Questions can only be edited while the examination is a draft.", "error");
            return "redirect:/teacher/exams/" + exam.getId();
        }

        QuestionForm form = new QuestionForm();
        form.setText(question.getText());
        form.setMarks(question.getMarks());

        model.addAttribute("form", form);
        model.addAttribute("exam", exam);
        model.addAttribute("question", question);
        return "teacher/question_form";
    }

    @PostMapping("/exams/{examId}/questions/{questionId}/edit")
    public String handleQuestionEdit(@PathVariable("examId") Long examId,
                                     @PathVariable("questionId") Long questionId,
                                     @ModelAttribute("form") @Valid QuestionForm form,
                                     BindingResult bindingResult,
                                     @AuthenticationPrincipal UserPrincipal principal,
                                     HttpServletRequest request,
                                     Model model) {
        Examination exam = getOwnedExamOr404(examId, principal);
        Question question = questionRepository.findByIdAndExaminationId(questionId, exam.getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Question not found"));

        if (!exam.isDraft()) {
            flashService.addFlash(request, "Questions can only be edited while the examination is a draft.", "error");
            return "redirect:/teacher/exams/" + exam.getId();
        }

        ParsedOptions parsed = parseOptionsFromRequest(request, question);
        if (bindingResult.hasErrors() || parsed.error() != null) {
            if (parsed.error() != null) {
                flashService.addFlash(request, parsed.error(), "error");
            }
            model.addAttribute("exam", exam);
            model.addAttribute("question", question);
            return "teacher/question_form";
        }

        question.setText(form.getText().trim());
        question.setMarks(form.getMarks());
        question.setUpdatedAt(examService.utcnow());

        if (question.getOptions() != null) {
            answerOptionRepository.deleteAll(question.getOptions());
            question.getOptions().clear();
        }
        answerOptionRepository.flush();

        for (AnswerOption opt : parsed.options()) {
            opt.setQuestion(question);
            answerOptionRepository.save(opt);
        }
        questionRepository.save(question);

        examService.recomputeMaxMarks(exam);
        examinationRepository.save(exam);

        auditService.logAction(AuditService.QUESTION_UPDATED, principal.getId(), false,
                principal.getInstitutionId(), "question", question.getId(), null);

        flashService.addFlash(request, "Question updated.", "success");
        return "redirect:/teacher/exams/" + exam.getId();
    }

    @PostMapping("/exams/{examId}/questions/{questionId}/delete")
    public String handleQuestionDelete(@PathVariable("examId") Long examId,
                                       @PathVariable("questionId") Long questionId,
                                       @AuthenticationPrincipal UserPrincipal principal,
                                       HttpServletRequest request) {
        Examination exam = getOwnedExamOr404(examId, principal);
        Question question = questionRepository.findByIdAndExaminationId(questionId, exam.getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Question not found"));

        if (!exam.isDraft()) {
            flashService.addFlash(request, "Questions can only be removed while the examination is a draft.", "error");
            return "redirect:/teacher/exams/" + exam.getId();
        }

        questionRepository.delete(question);
        questionRepository.flush();

        List<Question> remaining = questionRepository.findByExaminationIdOrderByOrderIndexAsc(exam.getId());
        for (int i = 0; i < remaining.size(); i++) {
            remaining.get(i).setOrderIndex(i);
            questionRepository.save(remaining.get(i));
        }

        examService.recomputeMaxMarks(exam);
        examinationRepository.save(exam);

        auditService.logAction(AuditService.QUESTION_DELETED, principal.getId(), false,
                principal.getInstitutionId(), "question", questionId, null);

        flashService.addFlash(request, "Question removed.", "success");
        return "redirect:/teacher/exams/" + exam.getId();
    }

    @PostMapping("/exams/{examId}/questions/{questionId}/move")
    public String handleQuestionMove(@PathVariable("examId") Long examId,
                                     @PathVariable("questionId") Long questionId,
                                     @RequestParam("direction") String direction,
                                     @AuthenticationPrincipal UserPrincipal principal,
                                     HttpServletRequest request) {
        Examination exam = getOwnedExamOr404(examId, principal);
        Question question = questionRepository.findByIdAndExaminationId(questionId, exam.getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Question not found"));

        if (!exam.isDraft()) {
            flashService.addFlash(request, "Questions can only be reordered while the examination is a draft.", "error");
            return "redirect:/teacher/exams/" + exam.getId();
        }

        List<Question> questions = questionRepository.findByExaminationIdOrderByOrderIndexAsc(exam.getId());
        int idx = -1;
        for (int i = 0; i < questions.size(); i++) {
            if (questions.get(i).getId().equals(question.getId())) {
                idx = i;
                break;
            }
        }

        int swapWith = "up".equalsIgnoreCase(direction) ? idx - 1 : idx + 1;
        if (swapWith >= 0 && swapWith < questions.size()) {
            Question q1 = questions.get(idx);
            Question q2 = questions.get(swapWith);
            int temp = q1.getOrderIndex();
            q1.setOrderIndex(q2.getOrderIndex());
            q2.setOrderIndex(temp);
            questionRepository.save(q1);
            questionRepository.save(q2);
        }

        return "redirect:/teacher/exams/" + exam.getId();
    }

    @GetMapping("/exams/{examId}/results")
    public String examResults(@PathVariable("examId") Long examId,
                             @RequestParam(value = "page", defaultValue = "1") int page,
                             @AuthenticationPrincipal UserPrincipal principal,
                             Model model) {
        Examination exam = getOwnedExamOr404(examId, principal);
        int pageIndex = Math.max(0, page - 1);
        Page<ExaminationAttempt> springPage = attemptRepository.findByExaminationIdOrderByCreatedAtDesc(
                exam.getId(), PageRequest.of(pageIndex, RESULTS_PER_PAGE));

        Pagination<ExaminationAttempt> pagination = new Pagination<>(springPage);
        model.addAttribute("exam", exam);
        model.addAttribute("attempts", springPage.getContent());
        model.addAttribute("pagination", pagination);
        return "teacher/exam_results";
    }

    @GetMapping("/classrooms")
    public String classroomList(@AuthenticationPrincipal UserPrincipal principal, Model model) {
        List<Classroom> classrooms = principal.getRole().equals(User.ROLE_ADMIN)
                ? classroomRepository.findByInstitutionIdOrderByCreatedAtDesc(principal.getInstitutionId())
                : classroomRepository.findByTeacherIdOrderByCreatedAtDesc(principal.getId());

        model.addAttribute("classrooms", classrooms);
        return "teacher/classroom_list";
    }

    @GetMapping("/classrooms/new")
    public String showClassroomNew(Model model) {
        model.addAttribute("form", new ClassroomForm());
        return "teacher/classroom_form";
    }

    @PostMapping("/classrooms/new")
    public String handleClassroomNew(@ModelAttribute("form") @Valid ClassroomForm form,
                                     BindingResult bindingResult,
                                     @AuthenticationPrincipal UserPrincipal principal,
                                     HttpServletRequest request) {
        if (bindingResult.hasErrors()) {
            return "teacher/classroom_form";
        }

        String joinCode = classroomService.generateJoinCode();
        Classroom classroom = new Classroom(
                principal.getInstitutionId(),
                principal.getUser(),
                form.getName().trim(),
                form.getSubject() != null && !form.getSubject().isBlank() ? form.getSubject().trim() : null,
                joinCode
        );

        Classroom saved = classroomRepository.saveAndFlush(classroom);
        auditService.logAction(AuditService.CLASSROOM_CREATED, principal.getId(), false,
                principal.getInstitutionId(), "classroom", saved.getId(), null);

        flashService.addFlash(request, "Classroom created. Share the join code or link with your students.", "success");
        return "redirect:/teacher/classrooms/" + saved.getId();
    }

    @GetMapping("/classrooms/{classroomId}")
    public String classroomDetail(@PathVariable("classroomId") Long classroomId,
                                  @AuthenticationPrincipal UserPrincipal principal,
                                  Model model) {
        Classroom classroom = getManagedClassroomOr404(classroomId, principal);
        List<ClassroomMembership> memberships = membershipRepository.findByClassroomId(classroom.getId());
        memberships.sort(Comparator.comparing(m -> m.getStudent().getName()));

        List<Examination> exams = examinationRepository.findByClassroomIdOrderByCreatedAtDesc(classroom.getId());

        model.addAttribute("classroom", classroom);
        model.addAttribute("memberships", memberships);
        model.addAttribute("exams", exams);
        model.addAttribute("add_student_form", new AddStudentForm());
        return "teacher/classroom_detail";
    }

    @PostMapping("/classrooms/{classroomId}/add-student")
    public String handleAddStudent(@PathVariable("classroomId") Long classroomId,
                                   @ModelAttribute("add_student_form") @Valid AddStudentForm form,
                                   BindingResult bindingResult,
                                   @AuthenticationPrincipal UserPrincipal principal,
                                   HttpServletRequest request) {
        Classroom classroom = getManagedClassroomOr404(classroomId, principal);

        if (bindingResult.hasErrors()) {
            bindingResult.getAllErrors().forEach(err -> flashService.addFlash(request, err.getDefaultMessage(), "error"));
            return "redirect:/teacher/classrooms/" + classroom.getId();
        }

        String email = form.getEmail().trim().toLowerCase();
        Optional<User> studentOpt = userRepository.findByEmailIgnoreCaseAndInstitutionIdAndRole(
                email, classroom.getInstitutionId(), User.ROLE_STUDENT);

        if (studentOpt.isEmpty()) {
            flashService.addFlash(request, "No student with that email was found in your institution.", "error");
            return "redirect:/teacher/classrooms/" + classroom.getId();
        }

        User student = studentOpt.get();
        if (membershipRepository.findByClassroomIdAndStudentId(classroom.getId(), student.getId()).isPresent()) {
            flashService.addFlash(request, "That student is already in this classroom.", "error");
            return "redirect:/teacher/classrooms/" + classroom.getId();
        }

        ClassroomMembership membership = new ClassroomMembership(classroom, student, ClassroomMembership.ADDED_BY_TEACHER);
        try {
            membershipRepository.saveAndFlush(membership);
            auditService.logAction(AuditService.CLASSROOM_STUDENT_ADDED, principal.getId(), false,
                    classroom.getInstitutionId(), "classroom", classroom.getId(), null);
        } catch (DataIntegrityViolationException e) {
            flashService.addFlash(request, "That student is already in this classroom.", "error");
            return "redirect:/teacher/classrooms/" + classroom.getId();
        }

        flashService.addFlash(request, "Added " + student.getName() + " to " + classroom.getName() + ".", "success");
        return "redirect:/teacher/classrooms/" + classroom.getId();
    }

    @PostMapping("/classrooms/{classroomId}/bulk-add")
    public String handleBulkAdd(@PathVariable("classroomId") Long classroomId,
                                @RequestParam(value = "roster_csv", required = false) MultipartFile file,
                                @AuthenticationPrincipal UserPrincipal principal,
                                HttpServletRequest request) {
        Classroom classroom = getManagedClassroomOr404(classroomId, principal);

        if (file == null || file.isEmpty() || file.getOriginalFilename() == null || file.getOriginalFilename().isBlank()) {
            flashService.addFlash(request, "Choose a CSV file to import.", "error");
            return "redirect:/teacher/classrooms/" + classroom.getId();
        }

        try {
            ClassroomService.BulkImportResult result = classroomService.bulkImportStudents(classroom, file.getInputStream(), principal.getId());

            if (result.added().isEmpty() && result.alreadyMember().isEmpty() && result.notFound().isEmpty()) {
                flashService.addFlash(request, "That CSV had no email addresses in it.", "error");
                return "redirect:/teacher/classrooms/" + classroom.getId();
            }

            if (!result.added().isEmpty()) {
                flashService.addFlash(request, "Added " + result.added().size() + " student(s) to " + classroom.getName() + ".", "success");
            }
            if (!result.alreadyMember().isEmpty()) {
                String preview = String.join(", ", result.alreadyMember().subList(0, Math.min(5, result.alreadyMember().size())));
                if (result.alreadyMember().size() > 5) preview += "…";
                flashService.addFlash(request, result.alreadyMember().size() + " row(s) were already members: " + preview, "info");
            }
            if (!result.notFound().isEmpty()) {
                String preview = String.join(", ", result.notFound().subList(0, Math.min(5, result.notFound().size())));
                if (result.notFound().size() > 5) preview += "…";
                flashService.addFlash(request, result.notFound().size() + " email(s) matched no student account in your institution: " + preview, "warning");
            }

        } catch (Exception e) {
            flashService.addFlash(request, "Could not read that file as UTF-8 text. Export the CSV as UTF-8 and try again.", "error");
        }

        return "redirect:/teacher/classrooms/" + classroom.getId();
    }

    @PostMapping("/classrooms/{classroomId}/students/{studentId}/remove")
    public String handleRemoveStudent(@PathVariable("classroomId") Long classroomId,
                                      @PathVariable("studentId") Long studentId,
                                      @AuthenticationPrincipal UserPrincipal principal,
                                      HttpServletRequest request) {
        Classroom classroom = getManagedClassroomOr404(classroomId, principal);
        ClassroomMembership membership = membershipRepository.findByClassroomIdAndStudentId(classroom.getId(), studentId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Membership not found"));

        membershipRepository.delete(membership);
        membershipRepository.flush();

        auditService.logAction(AuditService.CLASSROOM_STUDENT_REMOVED, principal.getId(), false,
                classroom.getInstitutionId(), "classroom", classroom.getId(), null);

        flashService.addFlash(request, "Student removed from the classroom.", "success");
        return "redirect:/teacher/classrooms/" + classroom.getId();
    }

    @PostMapping("/classrooms/{classroomId}/archive")
    public String handleArchiveClassroom(@PathVariable("classroomId") Long classroomId,
                                         @AuthenticationPrincipal UserPrincipal principal,
                                         HttpServletRequest request) {
        Classroom classroom = getManagedClassroomOr404(classroomId, principal);
        if (!classroom.isActive()) {
            flashService.addFlash(request, "That classroom is already archived.", "error");
            return "redirect:/teacher/classrooms/" + classroom.getId();
        }

        classroom.setActive(false);
        classroomRepository.save(classroom);

        auditService.logAction(AuditService.CLASSROOM_ARCHIVED, principal.getId(), false,
                classroom.getInstitutionId(), "classroom", classroom.getId(), null);

        flashService.addFlash(request, "\"" + classroom.getName() + "\" is archived. Existing members keep their exam history, but the join code/link no longer works until you reactivate it.", "success");
        return "redirect:/teacher/classrooms/" + classroom.getId();
    }

    @PostMapping("/classrooms/{classroomId}/reactivate")
    public String handleReactivateClassroom(@PathVariable("classroomId") Long classroomId,
                                            @AuthenticationPrincipal UserPrincipal principal,
                                            HttpServletRequest request) {
        Classroom classroom = getManagedClassroomOr404(classroomId, principal);
        if (classroom.isActive()) {
            flashService.addFlash(request, "That classroom is already active.", "error");
            return "redirect:/teacher/classrooms/" + classroom.getId();
        }

        classroom.setActive(true);
        classroomRepository.save(classroom);

        auditService.logAction(AuditService.CLASSROOM_REACTIVATED, principal.getId(), false,
                classroom.getInstitutionId(), "classroom", classroom.getId(), null);

        flashService.addFlash(request, "\"" + classroom.getName() + "\" is active again.", "success");
        return "redirect:/teacher/classrooms/" + classroom.getId();
    }

    @PostMapping("/classrooms/{classroomId}/regenerate-code")
    public String handleRegenerateCode(@PathVariable("classroomId") Long classroomId,
                                       @AuthenticationPrincipal UserPrincipal principal,
                                       HttpServletRequest request) {
        Classroom classroom = getManagedClassroomOr404(classroomId, principal);
        classroom.setJoinCode(classroomService.generateJoinCode());
        classroomRepository.save(classroom);

        auditService.logAction(AuditService.CLASSROOM_CODE_REGENERATED, principal.getId(), false,
                classroom.getInstitutionId(), "classroom", classroom.getId(), null);

        flashService.addFlash(request, "A new join code has been generated. The old code no longer works.", "success");
        return "redirect:/teacher/classrooms/" + classroom.getId();
    }
}
