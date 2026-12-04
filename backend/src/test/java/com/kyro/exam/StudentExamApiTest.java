package com.kyro.exam;

import com.kyro.admin.Institution;
import com.kyro.auth.User;
import com.kyro.classroom.Classroom;
import com.kyro.support.ApiClient;
import com.kyro.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Map;

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class StudentExamApiTest extends IntegrationTest {

    @Autowired ExaminationRepository exams;
    @Autowired ExaminationAttemptRepository attempts;

    record Setup(Institution inst, User teacher, User student, Classroom classroom, Examination exam, Question q) {}

    Setup setup(String resultVisibility) {
        Institution i = fx.institution();
        User t = fx.teacher(i);
        User s = fx.student(i);
        Classroom c = fx.classroom(t);
        fx.enroll(c, s);
        Examination e = fx.exam(t, c, Examination.PUBLISHED);
        e.setResultVisibility(resultVisibility);
        e = exams.save(e);
        Question q = fx.mcq(e, BigDecimal.valueOf(2), 0, "Right", "Wrong");
        return new Setup(i, t, s, c, e, q);
    }

    @Test
    void studentOutsideClassroomCannotSeeExam() throws Exception {
        Setup st = setup("immediate");
        User outsider = fx.student(st.inst());
        login(outsider.getEmail()).get("/api/student/exams/" + st.exam().getId()).andExpect(status().isNotFound());
    }

    @Test
    void questionsHiddenUntilAttemptStartsAndNeverLeakCorrectFlag() throws Exception {
        Setup st = setup("immediate");
        ApiClient s = login(st.student().getEmail());
        s.get("/api/student/exams/" + st.exam().getId())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.questions").isEmpty())
                .andExpect(jsonPath("$.questionsCount").value(1));
        s.post("/api/student/exams/" + st.exam().getId() + "/start").andExpect(status().isOk());
        s.get("/api/student/exams/" + st.exam().getId())
                .andExpect(jsonPath("$.questions[0].options[0]", not(hasKey("correct"))))
                .andExpect(jsonPath("$.questions[0].options[0].id").isNumber());
    }

    @Test
    void fullAttemptFlowScoresAndSubmitIsIdempotent() throws Exception {
        Setup st = setup("immediate");
        ApiClient s = login(st.student().getEmail());
        Long examId = st.exam().getId();
        s.post("/api/student/exams/" + examId + "/start").andExpect(status().isOk()).andExpect(jsonPath("$.status").value("in_progress"));
        Long right = st.q().getOptions().get(0).getId();
        s.post("/api/student/exams/" + examId + "/attempt/answer", Map.of("question_id", st.q().getId(), "option_id", right))
                .andExpect(status().isOk());
        s.get("/api/student/exams/" + examId + "/attempt/status").andExpect(jsonPath("$.answeredCount").value(1));
        s.post("/api/student/exams/" + examId + "/attempt/submit").andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("submitted")).andExpect(jsonPath("$.score").value(2.0));
        s.post("/api/student/exams/" + examId + "/attempt/submit").andExpect(status().isOk()).andExpect(jsonPath("$.status").value("submitted"));
        s.post("/api/student/exams/" + examId + "/attempt/answer", Map.of("question_id", st.q().getId(), "option_id", right))
                .andExpect(status().isConflict());
    }

    @Test
    void optionFromAnotherQuestionIsRejected() throws Exception {
        Setup st = setup("immediate");
        Question other = fx.mcq(st.exam(), BigDecimal.ONE, 1, "A", "B");
        ApiClient s = login(st.student().getEmail());
        s.post("/api/student/exams/" + st.exam().getId() + "/start");
        s.post("/api/student/exams/" + st.exam().getId() + "/attempt/answer",
                Map.of("questionId", st.q().getId(), "optionId", other.getOptions().get(0).getId())).andExpect(status().isBadRequest());
    }

    @Test
    void manualVisibilityHidesScoreUntilReleased() throws Exception {
        Setup st = setup("manual");
        ApiClient s = login(st.student().getEmail());
        Long examId = st.exam().getId();
        s.post("/api/student/exams/" + examId + "/start");
        s.post("/api/student/exams/" + examId + "/attempt/submit").andExpect(jsonPath("$.score").doesNotExist());
        s.get("/api/student/exams/" + examId + "/result").andExpect(jsonPath("$.visible").value(false)).andExpect(jsonPath("$.attempt.score").doesNotExist());
        login(st.teacher().getEmail()).post("/api/teacher/exams/" + examId + "/release-results").andExpect(status().isOk());
        s.get("/api/student/exams/" + examId + "/result").andExpect(jsonPath("$.visible").value(true)).andExpect(jsonPath("$.attempt.score").value(0.0));
    }

    @Test
    void expiredAttemptIsAutoSubmittedOnAccess() throws Exception {
        Setup st = setup("immediate");
        ApiClient s = login(st.student().getEmail());
        Long examId = st.exam().getId();
        s.post("/api/student/exams/" + examId + "/start");
        ExaminationAttempt a = attempts.findByExaminationIdAndStudentId(examId, st.student().getId()).orElseThrow();
        a.setDeadlineAt(OffsetDateTime.now(ZoneOffset.UTC).minusSeconds(1));
        attempts.save(a);
        s.get("/api/student/exams/" + examId + "/attempt/status").andExpect(jsonPath("$.status").value("expired"));
    }

    @Test
    void studentListShowsAttemptStatusAndIsPaginated() throws Exception {
        Setup st = setup("immediate");
        ApiClient s = login(st.student().getEmail());
        s.post("/api/student/exams/" + st.exam().getId() + "/start");
        s.get("/api/student/exams").andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].attemptStatus").value("in_progress"))
                .andExpect(jsonPath("$.totalElements").value(1));
    }

    @Test
    void teacherCannotUseStudentEndpoints() throws Exception {
        Setup st = setup("immediate");
        login(st.teacher().getEmail()).get("/api/student/exams").andExpect(status().isForbidden());
    }
}
