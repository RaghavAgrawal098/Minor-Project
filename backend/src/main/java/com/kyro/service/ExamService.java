package com.kyro.service;

import com.kyro.model.*;
import com.kyro.repository.ExaminationAttemptRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.*;

@Service
@RequiredArgsConstructor
public class ExamService {

    private final ExaminationAttemptRepository attemptRepository;
    private final AuditService auditService;

    public record ScoreResult(BigDecimal score, BigDecimal maxMarks, BigDecimal percentage, boolean passed) {}

    public OffsetDateTime utcnow() { return OffsetDateTime.now(ZoneOffset.UTC); }

    @Transactional
    public BigDecimal recomputeMaxMarks(Examination examination) {
        BigDecimal total = BigDecimal.ZERO;
        if (examination.getQuestions() != null) {
            for (Question q : examination.getQuestions()) {
                if (q.getMarks() != null) total = total.add(q.getMarks());
            }
        }
        examination.setMaxMarks(total.setScale(2, RoundingMode.HALF_EVEN));
        return total;
    }

    public List<String> validateSchedule(OffsetDateTime startsAt, OffsetDateTime endsAt, Integer durationMinutes) {
        List<String> errors = new ArrayList<>();
        if (startsAt == null || endsAt == null) {
            errors.add("Start and end date/time are required.");
            return errors;
        }
        if (!endsAt.isAfter(startsAt)) errors.add("The end time must be after the start time.");
        if (durationMinutes == null || durationMinutes <= 0) {
            errors.add("Duration must be a positive number of minutes.");
        } else if (endsAt.isAfter(startsAt)) {
            if (durationMinutes > Duration.between(startsAt, endsAt).toMinutes()) {
                errors.add("Duration cannot be longer than the examination's availability window.");
            }
        }
        return errors;
    }

    public List<String> validateExaminationSchedule(OffsetDateTime s, OffsetDateTime e, Integer d) {
        return validateSchedule(s, e, d);
    }

    public List<String> validateForPublication(Examination exam) {
        List<String> errors = new ArrayList<>();
        List<Question> questions = exam.getQuestions();
        if (questions == null || questions.isEmpty()) {
            errors.add("The examination needs at least one question before it can be published.");
        } else {
            for (Question q : questions) {
                int opts = q.getOptions() != null ? q.getOptions().size() : 0;
                long correct = q.getOptions() != null ? q.getOptions().stream().filter(AnswerOption::isCorrect).count() : 0;
                if (opts < 2) errors.add("Question " + (q.getOrderIndex() + 1) + " needs at least two options.");
                if (correct != 1) errors.add("Question " + (q.getOrderIndex() + 1) + " must have exactly one correct option.");
            }
        }
        errors.addAll(validateSchedule(exam.getStartsAt(), exam.getEndsAt(), exam.getDurationMinutes()));
        BigDecimal total = questions != null ? questions.stream()
                .map(q -> q.getMarks() != null ? q.getMarks() : BigDecimal.ZERO)
                .reduce(BigDecimal.ZERO, BigDecimal::add) : BigDecimal.ZERO;
        if (exam.getPassingMarks() != null && exam.getPassingMarks().compareTo(total) > 0) {
            errors.add("Passing marks cannot exceed the examination's total marks.");
        }
        return errors;
    }

    public OffsetDateTime computeDeadline(Examination exam, OffsetDateTime startedAt) {
        OffsetDateTime durationLimit = startedAt.plusMinutes(exam.getDurationMinutes());
        return durationLimit.isBefore(exam.getEndsAt()) ? durationLimit : exam.getEndsAt();
    }

    public ScoreResult scoreAttempt(ExaminationAttempt attempt) {
        Examination exam = attempt.getExamination();
        Map<Long, StudentAnswer> answers = new HashMap<>();
        if (attempt.getAnswers() != null) {
            for (StudentAnswer a : attempt.getAnswers()) answers.put(a.getQuestion().getId(), a);
        }
        BigDecimal raw = BigDecimal.ZERO;
        BigDecimal total = BigDecimal.ZERO;
        if (exam.getQuestions() != null) {
            for (Question q : exam.getQuestions()) {
                BigDecimal qMarks = q.getMarks() != null ? q.getMarks() : BigDecimal.ZERO;
                total = total.add(qMarks);
                StudentAnswer a = answers.get(q.getId());
                if (a == null || a.getSelectedOption() == null) continue;
                AnswerOption correct = q.getCorrectOption();
                if (correct != null && correct.getId().equals(a.getSelectedOption().getId())) {
                    raw = raw.add(qMarks);
                } else if (exam.isNegativeMarkingEnabled()) {
                    BigDecimal neg = exam.getNegativeMarkValue() != null ? exam.getNegativeMarkValue() : BigDecimal.ZERO;
                    raw = raw.subtract(neg);
                }
            }
        }
        if (raw.compareTo(BigDecimal.ZERO) < 0) raw = BigDecimal.ZERO;
        BigDecimal percentage = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_EVEN);
        boolean passed = false;
        if (total.compareTo(BigDecimal.ZERO) > 0) {
            percentage = raw.divide(total, 28, RoundingMode.HALF_EVEN).multiply(BigDecimal.valueOf(100)).setScale(2, RoundingMode.HALF_EVEN);
            BigDecimal passing = exam.getPassingMarks() != null ? exam.getPassingMarks() : BigDecimal.ZERO;
            passed = raw.compareTo(passing) >= 0;
        }
        return new ScoreResult(raw.setScale(2, RoundingMode.HALF_EVEN), total.setScale(2, RoundingMode.HALF_EVEN), percentage, passed);
    }

    @Transactional
    public ExaminationAttempt finalizeAttempt(ExaminationAttempt attempt, String status, Long actorUserId, boolean auto) {
        if (attempt.isFinal()) return attempt;
        ScoreResult res = scoreAttempt(attempt);
        attempt.setStatus(status);
        attempt.setSubmittedAt(utcnow());
        attempt.setScore(res.score());
        attempt.setMaxMarks(res.maxMarks());
        attempt.setPercentage(res.percentage());
        attempt.setPassed(res.passed());
        attemptRepository.saveAndFlush(attempt);
        auditService.logAction(
                auto ? AuditService.ATTEMPT_AUTO_SUBMITTED : AuditService.ATTEMPT_SUBMITTED,
                actorUserId != null ? actorUserId : attempt.getStudent().getId(),
                false, attempt.getExamination().getInstitutionId(), "examination_attempt", attempt.getId(), null
        );
        return attempt;
    }

    @Transactional
    public ExaminationAttempt ensureNotExpired(ExaminationAttempt attempt) {
        if (ExaminationAttempt.ATTEMPT_IN_PROGRESS.equals(attempt.getStatus()) && !utcnow().isBefore(attempt.getDeadlineAt())) {
            finalizeAttempt(attempt, ExaminationAttempt.ATTEMPT_EXPIRED, null, true);
        }
        return attempt;
    }
}
