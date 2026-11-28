package com.kyro.web.api;

import com.kyro.model.*;
import com.kyro.repository.*;
import com.kyro.security.UserPrincipal;
import com.kyro.service.AuditService;
import com.kyro.service.ExamService;
import com.kyro.web.dto.ExaminationForm;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.*;

@RestController
@RequestMapping("/api/teacher/exams")
@RequiredArgsConstructor
public class ApiTeacherExamController {

    private final ExaminationRepository examRepository;
    private final ExaminationAttemptRepository attemptRepository;
    private final ClassroomRepository classroomRepository;
    private final ExamService examService;
    private final AuditService auditService;

    @GetMapping
    public ResponseEntity<?> listExams(@RequestParam(defaultValue = "0") int page, @AuthenticationPrincipal UserPrincipal principal) {
        var pageResult = User.ROLE_ADMIN.equals(principal.getRole())
                ? examRepository.findByInstitutionIdOrderByCreatedAtDesc(principal.getInstitutionId(), PageRequest.of(page, 20))
                : examRepository.findByTeacherIdOrderByCreatedAtDesc(principal.getId(), PageRequest.of(page, 20));
        return ResponseEntity.ok(Map.of("content", pageResult.getContent().stream().map(this::dtoExam).toList(),
                "totalElements", pageResult.getTotalElements(), "totalPages", pageResult.getTotalPages()));
    }

    @PostMapping
    public ResponseEntity<?> createExam(@Valid @RequestBody ExaminationForm form, @AuthenticationPrincipal UserPrincipal principal) {
        OffsetDateTime starts;
        OffsetDateTime ends;
        try {
            starts = parseDateTime(form.getStartsAt());
            ends = parseDateTime(form.getEndsAt());
        } catch (java.time.format.DateTimeParseException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid date/time format.");
        }
        List<String> errors = examService.validateSchedule(starts, ends, form.getDurationMinutes());
        if (!errors.isEmpty()) return ResponseEntity.badRequest().body(Map.of("errors", errors));

        Classroom classroom = null;
        if (form.getClassroomId() != null && form.getClassroomId() > 0) {
            // Teachers may only attach exams to a classroom they own in their own institution;
            // admins may use any classroom in their institution.
            classroom = (User.ROLE_ADMIN.equals(principal.getRole())
                    ? classroomRepository.findByIdAndInstitutionId(form.getClassroomId(), principal.getInstitutionId())
                    : classroomRepository.findByIdAndTeacherId(form.getClassroomId(), principal.getId()))
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Classroom not found."));
        }

        Examination exam = new Examination();
        exam.setInstitutionId(principal.getInstitutionId());
        exam.setTeacher(principal.getUser());
        exam.setClassroom(classroom);
        exam.setTitle(form.getTitle().trim());
        exam.setDescription(form.getDescription());
        exam.setSubject(form.getSubject());
        exam.setStartsAt(starts);
        exam.setEndsAt(ends);
        exam.setDurationMinutes(form.getDurationMinutes());
        exam.setPassingMarks(form.getPassingMarks());
        exam.setNegativeMarkingEnabled(form.isNegativeMarkingEnabled());
        exam.setNegativeMarkValue(form.getNegativeMarkValue());
        exam.setResultVisibility(form.getResultVisibility());
        exam.setStatus(Examination.EXAM_DRAFT);

        Examination saved = examRepository.save(exam);
        auditService.logAction(AuditService.EXAM_CREATED, principal.getId(), false, principal.getInstitutionId(), "examination", saved.getId(), null);
        return ResponseEntity.status(HttpStatus.CREATED).body(dtoExam(saved));
    }

    @GetMapping("/{id}")
    public ResponseEntity<?> getExam(@PathVariable Long id, @AuthenticationPrincipal UserPrincipal principal) {
        Examination exam = getOwnedExamOr404(id, principal);
        return ResponseEntity.ok(dtoExam(exam));
    }

    @PostMapping("/{id}/publish")
    public ResponseEntity<?> publishExam(@PathVariable Long id, @AuthenticationPrincipal UserPrincipal principal) {
        Examination exam = getOwnedExamOr404(id, principal);
        if (!exam.isDraft()) return ResponseEntity.badRequest().body(Map.of("error", "Only draft examinations can be published."));
        List<String> errors = examService.validateForPublication(exam);
        if (!errors.isEmpty()) return ResponseEntity.badRequest().body(Map.of("errors", errors));

        exam.setStatus(Examination.EXAM_PUBLISHED);
        exam.setPublishedAt(examService.utcnow());
        examRepository.save(exam);
        auditService.logAction(AuditService.EXAM_PUBLISHED, principal.getId(), false, exam.getInstitutionId(), "examination", exam.getId(), null);
        return ResponseEntity.ok(dtoExam(exam));
    }

    @PostMapping("/{id}/close")
    public ResponseEntity<?> closeExam(@PathVariable Long id, @AuthenticationPrincipal UserPrincipal principal) {
        Examination exam = getOwnedExamOr404(id, principal);
        if (!exam.isPublished()) return ResponseEntity.badRequest().body(Map.of("error", "Only published examinations can be closed."));
        exam.setStatus(Examination.EXAM_CLOSED);
        exam.setClosedAt(examService.utcnow());
        examRepository.save(exam);
        auditService.logAction(AuditService.EXAM_CLOSED, principal.getId(), false, exam.getInstitutionId(), "examination", exam.getId(), null);
        return ResponseEntity.ok(dtoExam(exam));
    }

    @PostMapping("/{id}/release-results")
    public ResponseEntity<?> releaseResults(@PathVariable Long id, @AuthenticationPrincipal UserPrincipal principal) {
        Examination exam = getOwnedExamOr404(id, principal);
        exam.setResultsReleased(true);
        examRepository.save(exam);
        auditService.logAction(AuditService.EXAM_RESULTS_RELEASED, principal.getId(), false, exam.getInstitutionId(), "examination", exam.getId(), null);
        return ResponseEntity.ok(Map.of("resultsReleased", true));
    }

    @GetMapping("/{id}/results")
    public ResponseEntity<?> examResults(@PathVariable Long id, @RequestParam(defaultValue = "0") int page, @AuthenticationPrincipal UserPrincipal principal) {
        Examination exam = getOwnedExamOr404(id, principal);
        var pageResult = attemptRepository.findByExaminationIdOrderByStartedAtDesc(exam.getId(), PageRequest.of(page, 50));
        return ResponseEntity.ok(Map.of("attempts", pageResult.getContent().stream().map(a -> Map.of(
                "studentName", a.getStudent().getName(), "studentEmail", a.getStudent().getEmail(),
                "status", a.getStatus(), "score", a.getScore() != null ? a.getScore() : "",
                "percentage", a.getPercentage() != null ? a.getPercentage() : "", "passed", a.getPassed() != null ? a.getPassed() : false
        )).toList(), "total", pageResult.getTotalElements()));
    }

    private Examination getOwnedExamOr404(Long id, UserPrincipal principal) {
        return (User.ROLE_ADMIN.equals(principal.getRole())
                ? examRepository.findByIdAndInstitutionId(id, principal.getInstitutionId())
                : examRepository.findByIdAndTeacherId(id, principal.getId()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Exam not found"));
    }

    private OffsetDateTime parseDateTime(String raw) {
        String trimmed = raw == null ? "" : raw.trim();
        try {
            return LocalDateTime.parse(trimmed, DateTimeFormatter.ISO_LOCAL_DATE_TIME).atOffset(ZoneOffset.UTC);
        } catch (java.time.format.DateTimeParseException primaryEx) {
            try {
                return LocalDateTime.parse(trimmed, DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm")).atOffset(ZoneOffset.UTC);
            } catch (java.time.format.DateTimeParseException secondaryEx) {
                throw primaryEx;
            }
        }
    }

    private Map<String, Object> dtoExam(Examination e) {
        Map<String, Object> dto = new HashMap<>();
        dto.put("id", e.getId());
        dto.put("title", e.getTitle());
        dto.put("description", e.getDescription() != null ? e.getDescription() : "");
        dto.put("subject", e.getSubject() != null ? e.getSubject() : "");
        dto.put("status", e.getStatus());
        dto.put("durationMinutes", e.getDurationMinutes());
        dto.put("maxMarks", e.getMaxMarks());
        dto.put("passingMarks", e.getPassingMarks());
        dto.put("negativeMarkingEnabled", e.isNegativeMarkingEnabled());
        dto.put("negativeMarkValue", e.getNegativeMarkValue());
        dto.put("resultVisibility", e.getResultVisibility());
        dto.put("resultsReleased", e.isResultsReleased());
        dto.put("questionsCount", e.getQuestions() != null ? e.getQuestions().size() : 0);
        dto.put("classroomId", e.getClassroom() != null ? e.getClassroom().getId() : null);
        dto.put("startsAt", e.getStartsAt().toString());
        dto.put("endsAt", e.getEndsAt().toString());
        return dto;
    }
}
