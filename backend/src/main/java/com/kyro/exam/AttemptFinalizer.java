package com.kyro.exam;

import com.kyro.audit.AuditService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Lazy;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.List;

/** Scores and finalizes attempts. Expired attempts are finalized lazily on access and by a catch-up sweeper. */
@Slf4j
@Service
@Lazy(false)
@RequiredArgsConstructor
public class AttemptFinalizer {

    private final ExaminationAttemptRepository attempts;
    private final QuestionRepository questions;
    private final StudentAnswerRepository answers;
    private final ScoringService scoring;
    private final AuditService audit;
    private final Clock clock;

    @Transactional
    public ExaminationAttempt ensureNotExpired(ExaminationAttempt a) {
        if (a.isInProgress() && !OffsetDateTime.now(clock).isBefore(a.getDeadlineAt())) {
            finalizeAttempt(a, ExaminationAttempt.EXPIRED, null, true);
        }
        return a;
    }

    @Transactional
    public ExaminationAttempt finalizeAttempt(ExaminationAttempt a, String status, Long actorId, boolean auto) {
        if (a.isFinal()) return a;
        Examination e = a.getExamination();
        var res = scoring.score(e, questions.findWithOptions(e.getId()), answers.findByAttemptId(a.getId()));
        a.setStatus(status);
        a.setSubmittedAt(OffsetDateTime.now(clock));
        a.setScore(res.score());
        a.setMaxMarks(res.maxMarks());
        a.setPercentage(res.percentage());
        a.setPassed(res.passed());
        attempts.saveAndFlush(a);
        audit.log(auto ? AuditService.ATTEMPT_AUTO_SUBMITTED : AuditService.ATTEMPT_SUBMITTED,
                actorId != null ? actorId : a.getStudent().getId(), e.getInstitutionId(), "examination_attempt", a.getId());
        return a;
    }

    /** Catch-up: finalizes every in-progress attempt past its deadline (safe to run repeatedly, e.g. after a cold start). */
    @Scheduled(fixedDelayString = "${kyro.scheduling.expiry-sweep-ms:60000}", initialDelay = 15000)
    @Transactional
    public int sweepExpired() {
        List<Long> ids = attempts.findExpiredInProgressIds(OffsetDateTime.now(clock));
        for (Long id : ids) attempts.findById(id).ifPresent(this::ensureNotExpired);
        if (!ids.isEmpty()) log.info("Auto-submitted {} expired attempt(s)", ids.size());
        return ids.size();
    }
}
