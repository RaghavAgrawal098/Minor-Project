package com.kyro.web.api;

import com.kyro.model.Examination;
import com.kyro.model.User;
import com.kyro.support.ApiTestSupport;
import com.kyro.support.TestSupport;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class ApiTeacherQuestionControllerTest {

    @Autowired
    private TestSupport support;
    @Autowired
    private ApiTestSupport api;

    @Test
    void rejectsQuestionWithNoCorrectOption() throws Exception {
        User teacher = support.createUser("QT1", "qt1@test.com", User.ROLE_TEACHER, "teacherpass123", true);
        Examination exam = support.createExam(teacher, "Q Exam 1", Examination.EXAM_DRAFT, 30, BigDecimal.ZERO);
        ApiTestSupport.AuthedSession session = api.login("qt1@test.com", "teacherpass123");

        Map<String, Object> body = Map.of(
                "text", "Pick one",
                "marks", 2,
                "options", List.of(Map.of("text", "A", "correct", false), Map.of("text", "B", "correct", false))
        );
        api.postJson("/api/teacher/exams/" + exam.getId() + "/questions", body, session)
                .andExpect(status().isBadRequest());
    }

    @Test
    void rejectsQuestionWithTwoCorrectOptions() throws Exception {
        User teacher = support.createUser("QT2", "qt2@test.com", User.ROLE_TEACHER, "teacherpass123", true);
        Examination exam = support.createExam(teacher, "Q Exam 2", Examination.EXAM_DRAFT, 30, BigDecimal.ZERO);
        ApiTestSupport.AuthedSession session = api.login("qt2@test.com", "teacherpass123");

        Map<String, Object> body = Map.of(
                "text", "Pick one",
                "marks", 2,
                "options", List.of(Map.of("text", "A", "correct", true), Map.of("text", "B", "correct", true))
        );
        api.postJson("/api/teacher/exams/" + exam.getId() + "/questions", body, session)
                .andExpect(status().isBadRequest());
    }

    @Test
    void rejectsBlankQuestionText() throws Exception {
        User teacher = support.createUser("QT3", "qt3@test.com", User.ROLE_TEACHER, "teacherpass123", true);
        Examination exam = support.createExam(teacher, "Q Exam 3", Examination.EXAM_DRAFT, 30, BigDecimal.ZERO);
        ApiTestSupport.AuthedSession session = api.login("qt3@test.com", "teacherpass123");

        Map<String, Object> body = Map.of(
                "text", "   ",
                "marks", 2,
                "options", List.of(Map.of("text", "A", "correct", true), Map.of("text", "B", "correct", false))
        );
        api.postJson("/api/teacher/exams/" + exam.getId() + "/questions", body, session)
                .andExpect(status().isBadRequest());
    }

    @Test
    void rejectsNonPositiveMarks() throws Exception {
        User teacher = support.createUser("QT4", "qt4@test.com", User.ROLE_TEACHER, "teacherpass123", true);
        Examination exam = support.createExam(teacher, "Q Exam 4", Examination.EXAM_DRAFT, 30, BigDecimal.ZERO);
        ApiTestSupport.AuthedSession session = api.login("qt4@test.com", "teacherpass123");

        Map<String, Object> body = Map.of(
                "text", "Valid text",
                "marks", 0,
                "options", List.of(Map.of("text", "A", "correct", true), Map.of("text", "B", "correct", false))
        );
        api.postJson("/api/teacher/exams/" + exam.getId() + "/questions", body, session)
                .andExpect(status().isBadRequest());
    }

    @Test
    void acceptsValidQuestion() throws Exception {
        User teacher = support.createUser("QT5", "qt5@test.com", User.ROLE_TEACHER, "teacherpass123", true);
        Examination exam = support.createExam(teacher, "Q Exam 5", Examination.EXAM_DRAFT, 30, BigDecimal.ZERO);
        ApiTestSupport.AuthedSession session = api.login("qt5@test.com", "teacherpass123");

        Map<String, Object> body = Map.of(
                "text", "Valid text",
                "marks", 2,
                "options", List.of(Map.of("text", "A", "correct", true), Map.of("text", "B", "correct", false))
        );
        api.postJson("/api/teacher/exams/" + exam.getId() + "/questions", body, session)
                .andExpect(status().isCreated());
    }
}
