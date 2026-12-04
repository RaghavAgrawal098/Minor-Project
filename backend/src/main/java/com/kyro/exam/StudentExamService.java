package com.kyro.exam;

import com.kyro.audit.AuditService;
import com.kyro.auth.UserRepository;
import com.kyro.common.ApiException;
import com.kyro.common.PageResponse;
import com.kyro.exam.dto.ExamDtos.*;
import com.kyro.security.SessionUser;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class StudentExamService {

    private final ExaminationRepository exams;
    private final QuestionRepository questions;
    private final ExaminationAttemptRepository attempts;
    private final StudentAnswerRepository answers;
    private final AnswerOptionRepository options;
    private final UserRepository users;
    private final ExamAccess access;
    private final AttemptFinalizer finalizer;
    private final AuditService audit;
    private final Clock clock;

    private OffsetDateTime now() { return OffsetDateTime.now(clock); }

    @Transactional
    public PageResponse<StudentExamResponse> list(SessionUser me, Pageable pageable) {
        Page<Examination> page = exams.findVisibleForStudent(me.institutionId(), access.studentClassroomIds(me), pageable);
        List<Long> ids = page.getContent().stream().map(Examination::getId).toList();
        Map<Long, ExaminationAttempt> byExam = ids.isEmpty() ? Map.of()
                : attempts.findForStudent(me.id(), ids).stream().collect(Collectors.toMap(a -> a.getExamination().getId(), Function.identity()));
        OffsetDateTime now = now();
        return PageResponse.of(page, e -> {
            ExaminationAttempt a = byExam.get(e.getId());
            if (a != null) finalizer.ensureNotExpired(a);
            return new StudentExamResponse(e.getId(), e.getTitle(), nz(e.getSubject()), e.getStatus(), e.getDurationMinutes(), e.getMaxMarks(),
                    e.getPassingMarks(), e.getStartsAt(), e.getEndsAt(), a != null ? a.getStatus() : null, e.isOpenForAttempts(now));
        });
    }

    @Transactional
    public StudentExamDetailResponse detail(SessionUser me, Long examId) {
        Examination e = access.visibleToStudent(examId, me);
        Optional<ExaminationAttempt> attempt = attempts.findByExaminationIdAndStudentId(e.getId(), me.id()).map(finalizer::ensureNotExpired);
        boolean inProgress = attempt.map(ExaminationAttempt::isInProgress).orElse(false);
        List<Question> qs = questions.findWithOptions(e.getId());
        List<StudentQuestion> visible = inProgress ? qs.stream().map(q -> new StudentQuestion(q.getId(), q.getText(), q.getMarks(),
                q.getOptions().stream().map(o -> new StudentOption(o.getId(), o.getText())).toList())).toList() : List.of();
        Map<Long, Long> saved = null;
        if (inProgress) {
            saved = new HashMap<>();
            for (StudentAnswer a : answers.findByAttemptId(attempt.get().getId())) {
                if (a.getSelectedOption() != null) saved.put(a.getQuestion().getId(), a.getSelectedOption().getId());
            }
        }
        return new StudentExamDetailResponse(e.getId(), e.getTitle(), nz(e.getSubject()), e.getStatus(), e.getDurationMinutes(), e.getMaxMarks(),
                e.getPassingMarks(), e.getStartsAt(), e.getEndsAt(), attempt.map(a -> toAttempt(a, e)).orElse(null), qs.size(), visible, saved);
    }

    @Transactional
    public AttemptResponse start(SessionUser me, Long examId) {
        Examination e = access.visibleToStudent(examId, me);
        Optional<ExaminationAttempt> existing = attempts.findByExaminationIdAndStudentId(e.getId(), me.id());
        if (existing.isPresent()) {
            ExaminationAttempt a = finalizer.ensureNotExpired(existing.get());
            if (!a.isInProgress()) throw ApiException.badRequest("Attempt already finished.");
            return toAttempt(a, e);
        }
        OffsetDateTime now = now();
        if (!e.isOpenForAttempts(now)) throw ApiException.badRequest("Exam is not open for attempts.");
        ExaminationAttempt a = new ExaminationAttempt();
        a.setExamination(e);
        a.setStudent(users.getReferenceById(me.id()));
        a.setStartedAt(now);
        OffsetDateTime byDuration = now.plusMinutes(e.getDurationMinutes());
        a.setDeadlineAt(byDuration.isBefore(e.getEndsAt()) ? byDuration : e.getEndsAt());
        a = attempts.saveAndFlush(a);
        audit.log(AuditService.ATTEMPT_STARTED, me.id(), me.institutionId(), "examination_attempt", a.getId());
        return toAttempt(a, e);
    }

    @Transactional
    public SaveAnswerResponse saveAnswer(SessionUser me, Long examId, SaveAnswerRequest req) {
        ExaminationAttempt a = inProgress(me, examId);
        Question q = questions.findByIdAndExaminationId(req.questionId(), examId).orElseThrow(() -> ApiException.notFound("Question"));
        StudentAnswer ans = answers.findByAttemptIdAndQuestionId(a.getId(), q.getId()).orElseGet(() -> new StudentAnswer(a, q));
        if (req.optionId() != null) {
            ans.setSelectedOption(options.findByIdAndQuestionId(req.optionId(), q.getId())
                    .orElseThrow(() -> ApiException.badRequest("Option does not belong to this question.")));
        } else {
            ans.setSelectedOption(null);
        }
        ans.setUpdatedAt(now());
        answers.save(ans);
        return new SaveAnswerResponse("saved", req.optionId());
    }

    @Transactional
    public AttemptResponse submit(SessionUser me, Long examId) {
        Examination e = access.visibleToStudent(examId, me);
        ExaminationAttempt a = attempts.findByExaminationIdAndStudentId(e.getId(), me.id()).orElseThrow(() -> ApiException.notFound("Attempt"));
        a = finalizer.ensureNotExpired(a);
        if (!a.isFinal()) finalizer.finalizeAttempt(a, ExaminationAttempt.SUBMITTED, me.id(), false);
        return toAttempt(a, e); // idempotent
    }

    @Transactional
    public AttemptStatusResponse status(SessionUser me, Long examId) {
        Examination e = access.visibleToStudent(examId, me);
        ExaminationAttempt a = finalizer.ensureNotExpired(attempts.findByExaminationIdAndStudentId(e.getId(), me.id())
                .orElseThrow(() -> ApiException.notFound("Attempt")));
        long answered = answers.findByAttemptId(a.getId()).stream().filter(x -> x.getSelectedOption() != null).count();
        return new AttemptStatusResponse(a.getStatus(), a.getDeadlineAt(), now(), answered);
    }

    @Transactional
    public StudentResultResponse result(SessionUser me, Long examId) {
        Examination e = access.visibleToStudent(examId, me);
        ExaminationAttempt a = finalizer.ensureNotExpired(attempts.findByExaminationIdAndStudentId(e.getId(), me.id())
                .orElseThrow(() -> ApiException.notFound("Attempt")));
        boolean visible = a.isFinal() && e.resultsVisibleToStudents(now());
        return new StudentResultResponse(visible, toAttempt(a, e, visible));
    }

    private ExaminationAttempt inProgress(SessionUser me, Long examId) {
        access.visibleToStudent(examId, me);
        ExaminationAttempt a = finalizer.ensureNotExpired(attempts.findByExaminationIdAndStudentId(examId, me.id())
                .orElseThrow(() -> ApiException.notFound("Attempt")));
        if (!a.isInProgress()) throw ApiException.conflict("Attempt is not in progress.");
        return a;
    }

    AttemptResponse toAttempt(ExaminationAttempt a, Examination e) {
        return toAttempt(a, e, a.isFinal() && e.resultsVisibleToStudents(now()));
    }

    AttemptResponse toAttempt(ExaminationAttempt a, Examination e, boolean scoreVisible) {
        return new AttemptResponse(a.getId(), a.getStatus(), a.getStartedAt(), a.getDeadlineAt(), now(),
                scoreVisible ? a.getScore() : null, scoreVisible ? a.getPercentage() : null, scoreVisible ? a.getPassed() : null);
    }

    private static String nz(String s) { return s == null ? "" : s; }
}
