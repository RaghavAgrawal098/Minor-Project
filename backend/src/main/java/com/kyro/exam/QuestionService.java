package com.kyro.exam;

import com.kyro.audit.AuditService;
import com.kyro.common.ApiException;
import com.kyro.exam.dto.ExamDtos.*;
import com.kyro.exam.importing.PdfQuestionParser;
import com.kyro.security.SessionUser;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class QuestionService {

    private final QuestionRepository questions;
    private final ExamAccess access;
    private final PdfQuestionParser pdfParser;
    private final AuditService audit;

    @Transactional(readOnly = true)
    public List<TeacherQuestion> list(SessionUser me, Long examId) {
        Examination e = access.managed(examId, me);
        return questions.findWithOptions(e.getId()).stream().map(QuestionService::toTeacher).toList();
    }

    @Transactional
    public TeacherQuestion add(SessionUser me, Long examId, QuestionRequest req) {
        Examination e = requireDraft(access.managed(examId, me));
        Question q = build(e, req.text(), req.marks(), req.options(), (int) questions.countByExaminationId(e.getId()));
        recomputeMaxMarks(e);
        audit.log(AuditService.QUESTION_CREATED, me.id(), me.institutionId(), "question", q.getId());
        return toTeacher(q);
    }

    @Transactional
    public ImportResult importPdf(SessionUser me, Long examId, InputStream pdf) {
        Examination e = requireDraft(access.managed(examId, me));
        List<PdfQuestionParser.ParsedQuestion> parsed;
        try {
            parsed = pdfParser.parse(pdfParser.extractText(pdf));
        } catch (IOException ex) {
            throw ApiException.badRequest("Could not read that PDF.");
        }
        if (parsed.isEmpty()) {
            throw ApiException.badRequest("No questions were recognized in that PDF. Each question must start with a number (\"1.\") " +
                    "and each option with a letter (\"A)\"), with a \"*\" marking the correct one.");
        }
        int next = (int) questions.countByExaminationId(e.getId());
        int added = 0;
        List<ImportIssue> skipped = new ArrayList<>();
        for (PdfQuestionParser.ParsedQuestion pq : parsed) {
            List<OptionRequest> opts = pq.options().stream().map(o -> new OptionRequest(o.text(), o.correct())).toList();
            String problem = problem(pq.text(), pq.marks(), opts);
            if (problem != null) {
                skipped.add(new ImportIssue(pq.sourceLineNumber(), snippet(pq.text()), problem));
                continue;
            }
            build(e, pq.text(), pq.marks(), opts, next + added++);
        }
        recomputeMaxMarks(e);
        if (added > 0) audit.log(AuditService.QUESTIONS_IMPORTED, me.id(), me.institutionId(), "examination", e.getId(), Map.of("added", added, "format", "pdf"));
        return new ImportResult(added, skipped);
    }

    @Transactional
    public void move(SessionUser me, Long examId, Long questionId, String direction) {
        Examination e = requireDraft(access.managed(examId, me));
        List<Question> qs = questions.findByExaminationIdOrderByOrderIndexAsc(e.getId());
        int idx = -1;
        for (int i = 0; i < qs.size(); i++) if (qs.get(i).getId().equals(questionId)) idx = i;
        if (idx < 0) throw ApiException.notFound("Question");
        int target = "up".equalsIgnoreCase(direction) ? idx - 1 : "down".equalsIgnoreCase(direction) ? idx + 1 : idx;
        if (target < 0 || target >= qs.size() || target == idx) return;
        int a = qs.get(idx).getOrderIndex();
        qs.get(idx).setOrderIndex(qs.get(target).getOrderIndex());
        qs.get(target).setOrderIndex(a); // unique (exam, order) is DEFERRABLE INITIALLY DEFERRED: checked at commit
    }

    @Transactional
    public void delete(SessionUser me, Long examId, Long questionId) {
        Examination e = requireDraft(access.managed(examId, me));
        Question q = questions.findByIdAndExaminationId(questionId, e.getId()).orElseThrow(() -> ApiException.notFound("Question"));
        e.getQuestions().remove(q);
        questions.delete(q);
        questions.flush();
        List<Question> rest = questions.findByExaminationIdOrderByOrderIndexAsc(e.getId());
        for (int i = 0; i < rest.size(); i++) rest.get(i).setOrderIndex(i);
        recomputeMaxMarks(e);
        audit.log(AuditService.QUESTION_DELETED, me.id(), me.institutionId(), "question", questionId);
    }

    Examination requireDraft(Examination e) {
        if (!e.isDraft()) throw ApiException.badRequest("Questions can only be changed while the exam is a draft.");
        return e;
    }

    static String problem(String text, BigDecimal marks, List<OptionRequest> options) {
        if (text == null || text.isBlank()) return "Question text is required.";
        if (marks == null || marks.signum() <= 0) return "Marks must be greater than zero.";
        if (options == null || options.size() < 2 || options.size() > 6) return "Between 2 and 6 options required.";
        if (options.stream().anyMatch(o -> o.text() == null || o.text().isBlank())) return "Option text cannot be blank.";
        if (options.stream().filter(OptionRequest::correct).count() != 1) return "Exactly one option must be marked correct.";
        return null;
    }

    private Question build(Examination e, String text, BigDecimal marks, List<OptionRequest> options, int order) {
        String problem = problem(text, marks, options);
        if (problem != null) throw ApiException.badRequest(problem);
        Question q = new Question();
        q.setExamination(e);
        q.setText(text.trim());
        q.setMarks(marks);
        q.setOrderIndex(order);
        for (int i = 0; i < options.size(); i++) q.getOptions().add(new AnswerOption(q, options.get(i).text().trim(), options.get(i).correct(), i));
        q = questions.save(q);
        e.getQuestions().add(q);
        return q;
    }

    void recomputeMaxMarks(Examination e) {
        questions.flush();
        BigDecimal total = questions.findByExaminationIdOrderByOrderIndexAsc(e.getId()).stream()
                .map(Question::getMarks).reduce(BigDecimal.ZERO, BigDecimal::add);
        e.setMaxMarks(total.setScale(2, RoundingMode.HALF_EVEN));
    }

    static String snippet(String s) {
        return s.length() > 60 ? s.substring(0, 60) + "..." : s;
    }

    static TeacherQuestion toTeacher(Question q) {
        return new TeacherQuestion(q.getId(), q.getText(), q.getMarks(), q.getOrderIndex(),
                q.getOptions().stream().map(o -> new TeacherOption(o.getId(), o.getText(), o.isCorrect())).toList());
    }
}
