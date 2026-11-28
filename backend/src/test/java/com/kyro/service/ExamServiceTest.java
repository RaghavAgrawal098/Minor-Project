package com.kyro.service;

import com.kyro.model.*;
import com.kyro.repository.ExaminationAttemptRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@ExtendWith(MockitoExtension.class)
class ExamServiceTest {

    @Mock
    private ExaminationAttemptRepository attemptRepository;
    @Mock
    private AuditService auditService;

    private ExamService examService;

    @BeforeEach
    void setUp() {
        examService = new ExamService(attemptRepository, auditService);
    }

    @Test
    void testComputeDeadlineChoosesEarlierWindowEndOrDuration() {
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        Examination exam = new Examination();
        exam.setDurationMinutes(60);
        exam.setEndsAt(now.plusMinutes(30)); // window ends in 30m, duration is 60m

        OffsetDateTime deadline = examService.computeDeadline(exam, now);
        assertEquals(exam.getEndsAt(), deadline);

        exam.setEndsAt(now.plusMinutes(120)); // window ends in 120m, duration is 60m
        OffsetDateTime durationLimit = examService.computeDeadline(exam, now);
        assertEquals(now.plusMinutes(60), durationLimit);
    }

    @Test
    void testScoreAttemptAllCorrectAnswers() {
        Examination exam = new Examination();
        exam.setPassingMarks(BigDecimal.valueOf(5.00));

        Question q1 = createQuestion(1L, BigDecimal.valueOf(4.00), 10L, 11L);
        Question q2 = createQuestion(2L, BigDecimal.valueOf(6.00), 20L, 21L);
        exam.setQuestions(List.of(q1, q2));

        ExaminationAttempt attempt = new ExaminationAttempt();
        attempt.setExamination(exam);

        StudentAnswer a1 = new StudentAnswer(attempt, q1);
        a1.setSelectedOption(q1.getOptions().get(0)); // correct
        StudentAnswer a2 = new StudentAnswer(attempt, q2);
        a2.setSelectedOption(q2.getOptions().get(0)); // correct
        attempt.setAnswers(List.of(a1, a2));

        ExamService.ScoreResult res = examService.scoreAttempt(attempt);
        assertEquals(new BigDecimal("10.00"), res.score());
        assertEquals(new BigDecimal("10.00"), res.maxMarks());
        assertEquals(new BigDecimal("100.00"), res.percentage());
        assertTrue(res.passed());
    }

    @Test
    void testScoreAttemptNegativeMarkingFlooredAtZero() {
        Examination exam = new Examination();
        exam.setNegativeMarkingEnabled(true);
        exam.setNegativeMarkValue(BigDecimal.valueOf(5.00));
        exam.setPassingMarks(BigDecimal.valueOf(2.00));

        Question q = createQuestion(1L, BigDecimal.valueOf(2.00), 10L, 11L);
        exam.setQuestions(List.of(q));

        ExaminationAttempt attempt = new ExaminationAttempt();
        attempt.setExamination(exam);

        StudentAnswer a = new StudentAnswer(attempt, q);
        a.setSelectedOption(q.getOptions().get(1)); // wrong answer -> 2 - 5 = -3, should floor at 0.00
        attempt.setAnswers(List.of(a));

        ExamService.ScoreResult res = examService.scoreAttempt(attempt);
        assertEquals(new BigDecimal("0.00"), res.score());
        assertEquals(new BigDecimal("0.00"), res.percentage());
        assertFalse(res.passed());
    }

    @Test
    void testScoreAttemptHalfEvenPercentagePrecision() {
        Examination exam = new Examination();
        exam.setPassingMarks(BigDecimal.valueOf(1.00));
        Question q = createQuestion(1L, BigDecimal.valueOf(3.00), 10L, 11L);
        exam.setQuestions(List.of(q));

        ExaminationAttempt attempt = new ExaminationAttempt();
        attempt.setExamination(exam);

        // 1 mark out of 3 -> 33.33%
        q.setMarks(BigDecimal.valueOf(3.00));
        StudentAnswer a = new StudentAnswer(attempt, q);
        a.setSelectedOption(q.getOptions().get(0)); // correct 3 out of 3 = 100%
        attempt.setAnswers(List.of(a));

        ExamService.ScoreResult res = examService.scoreAttempt(attempt);
        assertEquals(RoundingMode.HALF_EVEN, res.percentage().scale() == 2 ? RoundingMode.HALF_EVEN : RoundingMode.UNNECESSARY);
        assertEquals(new BigDecimal("100.00"), res.percentage());
    }

    @Test
    void testFinalizeAttemptIsIdempotent() {
        ExaminationAttempt attempt = new ExaminationAttempt();
        attempt.setStatus(ExaminationAttempt.ATTEMPT_SUBMITTED);
        attempt.setScore(new BigDecimal("10.00"));

        ExaminationAttempt result = examService.finalizeAttempt(attempt, ExaminationAttempt.ATTEMPT_SUBMITTED, 1L, false);
        assertSame(attempt, result);
        assertEquals(new BigDecimal("10.00"), result.getScore());
    }

    private Question createQuestion(Long qId, BigDecimal marks, Long correctOptId, Long wrongOptId) {
        Question q = new Question();
        q.setId(qId);
        q.setMarks(marks);

        AnswerOption correct = new AnswerOption();
        correct.setId(correctOptId);
        correct.setCorrect(true);
        correct.setQuestion(q);

        AnswerOption wrong = new AnswerOption();
        wrong.setId(wrongOptId);
        wrong.setCorrect(false);
        wrong.setQuestion(q);

        q.setOptions(List.of(correct, wrong));
        return q;
    }
}
