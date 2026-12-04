package com.kyro.exam;

import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class ScoringService {

    public record ScoreResult(BigDecimal score, BigDecimal maxMarks, BigDecimal percentage, boolean passed) {}

    public ScoreResult score(Examination exam, List<Question> questions, List<StudentAnswer> answers) {
        Map<Long, StudentAnswer> byQ = new HashMap<>();
        for (StudentAnswer a : answers) byQ.put(a.getQuestion().getId(), a);
        BigDecimal raw = BigDecimal.ZERO, total = BigDecimal.ZERO;
        for (Question q : questions) {
            total = total.add(q.getMarks());
            StudentAnswer a = byQ.get(q.getId());
            if (a == null || a.getSelectedOption() == null) continue;
            boolean correct = q.getOptions().stream().anyMatch(o -> o.isCorrect() && o.getId().equals(a.getSelectedOption().getId()));
            if (correct) raw = raw.add(q.getMarks());
            else if (exam.isNegativeMarkingEnabled()) raw = raw.subtract(exam.getNegativeMarkValue());
        }
        if (raw.signum() < 0) raw = BigDecimal.ZERO;
        BigDecimal pct = total.signum() > 0 ? raw.multiply(BigDecimal.valueOf(100)).divide(total, 2, RoundingMode.HALF_EVEN) : BigDecimal.ZERO.setScale(2);
        boolean passed = total.signum() > 0 && raw.compareTo(exam.getPassingMarks()) >= 0;
        return new ScoreResult(raw.setScale(2, RoundingMode.HALF_EVEN), total.setScale(2, RoundingMode.HALF_EVEN), pct, passed);
    }
}
