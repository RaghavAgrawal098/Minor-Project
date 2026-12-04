package com.kyro.exam;

import com.kyro.audit.AuditService;
import com.kyro.auth.UserRepository;
import com.kyro.classroom.Classroom;
import com.kyro.classroom.ClassroomRepository;
import com.kyro.common.ApiException;
import com.kyro.common.PageResponse;
import com.kyro.exam.dto.ExamDtos.*;
import com.kyro.security.SessionUser;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.*;

@Service
@RequiredArgsConstructor
public class TeacherExamService {

    private final ExaminationRepository exams;
    private final QuestionRepository questions;
    private final ExaminationAttemptRepository attempts;
    private final ClassroomRepository classrooms;
    private final UserRepository users;
    private final ExamAccess access;
    private final AuditService audit;
    private final Clock clock;

    @Transactional(readOnly = true)
    public PageResponse<TeacherExamResponse> list(SessionUser me, Pageable pageable) {
        Page<Examination> page = me.isAdmin() ? exams.findByInstitutionId(me.institutionId(), pageable) : exams.findByTeacherId(me.id(), pageable);
        Map<Long, Long> counts = questionCounts(page.getContent());
        return PageResponse.of(page, e -> toResponse(e, counts.getOrDefault(e.getId(), 0L)));
    }

    @Transactional(readOnly = true)
    public TeacherExamResponse get(SessionUser me, Long id) {
        Examination e = access.managed(id, me);
        return toResponse(e, questions.countByExaminationId(e.getId()));
    }

    @Transactional
    public TeacherExamResponse create(SessionUser me, ExamRequest req) {
        Examination e = new Examination();
        e.setInstitutionId(me.institutionId());
        e.setTeacher(users.getReferenceById(me.id()));
        apply(e, req, me);
        e = exams.save(e);
        audit.log(AuditService.EXAM_CREATED, me.id(), me.institutionId(), "examination", e.getId());
        return toResponse(e, 0);
    }

    void apply(Examination e, ExamRequest req, SessionUser me) {
        OffsetDateTime starts = ExamTime.parse(req.startsAt(), "startsAt");
        OffsetDateTime ends = ExamTime.parse(req.endsAt(), "endsAt");
        List<String> errors = validateSchedule(starts, ends, req.durationMinutes());
        if (!errors.isEmpty()) throw ApiException.validation(errors.get(0), Map.of("schedule", String.join(" ", errors)));
        Classroom classroom = null;
        if (req.classroomId() != null && req.classroomId() > 0) {
            classroom = (me.isAdmin() ? classrooms.findByIdAndInstitutionId(req.classroomId(), me.institutionId())
                    : classrooms.findByIdAndTeacherId(req.classroomId(), me.id()))
                    .orElseThrow(() -> ApiException.badRequest("Classroom not found."));
        }
        e.setClassroom(classroom);
        e.setTitle(req.title().trim());
        e.setDescription(req.description());
        e.setSubject(req.subject());
        e.setStartsAt(starts);
        e.setEndsAt(ends);
        e.setDurationMinutes(req.durationMinutes());
        e.setPassingMarks(req.passingMarks());
        e.setNegativeMarkingEnabled(req.negativeMarkingEnabled());
        e.setNegativeMarkValue(req.negativeMarkValue() != null ? req.negativeMarkValue() : BigDecimal.ZERO);
        e.setResultVisibility(req.resultVisibility() != null ? req.resultVisibility() : Examination.RESULT_IMMEDIATE);
        e.setUpdatedAt(OffsetDateTime.now(clock));
    }

    public static List<String> validateSchedule(OffsetDateTime starts, OffsetDateTime ends, Integer duration) {
        List<String> errors = new ArrayList<>();
        if (!ends.isAfter(starts)) errors.add("The end time must be after the start time.");
        else if (duration != null && duration > Duration.between(starts, ends).toMinutes())
            errors.add("Duration cannot be longer than the examination's availability window.");
        return errors;
    }

    @Transactional
    public TeacherExamResponse publish(SessionUser me, Long id) {
        Examination e = access.managed(id, me);
        if (!e.isDraft()) throw ApiException.badRequest("Only draft examinations can be published.");
        List<Question> qs = questions.findWithOptions(e.getId());
        List<String> errors = validateForPublication(e, qs);
        if (!errors.isEmpty()) throw ApiException.validation(errors.get(0), Map.of("publish", String.join(" ", errors)));
        e.setStatus(Examination.PUBLISHED);
        e.setPublishedAt(OffsetDateTime.now(clock));
        audit.log(AuditService.EXAM_PUBLISHED, me.id(), me.institutionId(), "examination", e.getId());
        return toResponse(e, qs.size());
    }

    List<String> validateForPublication(Examination e, List<Question> qs) {
        List<String> errors = new ArrayList<>();
        if (qs.isEmpty()) errors.add("The examination needs at least one question before it can be published.");
        for (Question q : qs) {
            long correct = q.getOptions().stream().filter(AnswerOption::isCorrect).count();
            if (q.getOptions().size() < 2) errors.add("Question " + (q.getOrderIndex() + 1) + " needs at least two options.");
            if (correct != 1) errors.add("Question " + (q.getOrderIndex() + 1) + " must have exactly one correct option.");
        }
        BigDecimal total = qs.stream().map(Question::getMarks).reduce(BigDecimal.ZERO, BigDecimal::add);
        if (e.getPassingMarks().compareTo(total) > 0) errors.add("Passing marks cannot exceed the examination's total marks.");
        return errors;
    }

    @Transactional
    public TeacherExamResponse close(SessionUser me, Long id) {
        Examination e = access.managed(id, me);
        if (!e.isPublished()) throw ApiException.badRequest("Only published examinations can be closed.");
        e.setStatus(Examination.CLOSED);
        e.setClosedAt(OffsetDateTime.now(clock));
        audit.log(AuditService.EXAM_CLOSED, me.id(), me.institutionId(), "examination", e.getId());
        return toResponse(e, questions.countByExaminationId(e.getId()));
    }

    @Transactional
    public ReleaseResponse release(SessionUser me, Long id) {
        Examination e = access.managed(id, me);
        e.setResultsReleased(true);
        audit.log(AuditService.EXAM_RESULTS_RELEASED, me.id(), me.institutionId(), "examination", e.getId());
        return new ReleaseResponse(true);
    }

    @Transactional(readOnly = true)
    public PageResponse<ResultRow> results(SessionUser me, Long id, Pageable pageable) {
        Examination e = access.managed(id, me);
        return PageResponse.of(attempts.findByExaminationId(e.getId(), pageable), a -> new ResultRow(a.getId(), a.getStudent().getId(),
                a.getStudent().getName(), a.getStudent().getEmail(), a.getStatus(), a.getScore(), a.getPercentage(), a.getPassed(),
                a.getStartedAt(), a.getSubmittedAt()));
    }

    Map<Long, Long> questionCounts(Collection<Examination> list) {
        if (list.isEmpty()) return Map.of();
        Map<Long, Long> out = new HashMap<>();
        for (Object[] r : exams.countQuestions(list.stream().map(Examination::getId).toList())) out.put((Long) r[0], (Long) r[1]);
        return out;
    }

    TeacherExamResponse toResponse(Examination e, long qCount) {
        return new TeacherExamResponse(e.getId(), e.getTitle(), e.getDescription() != null ? e.getDescription() : "",
                e.getSubject() != null ? e.getSubject() : "", e.getStatus(), e.getDurationMinutes(), e.getMaxMarks(), e.getPassingMarks(),
                e.isNegativeMarkingEnabled(), e.getNegativeMarkValue(), e.getResultVisibility(), e.isResultsReleased(), qCount,
                e.getClassroom() != null ? e.getClassroom().getId() : null, e.getStartsAt(), e.getEndsAt());
    }
}
