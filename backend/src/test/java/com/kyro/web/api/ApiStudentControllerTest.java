package com.kyro.web.api;

import com.kyro.model.*;
import com.kyro.support.ApiTestSupport;
import com.kyro.support.TestSupport;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.Map;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class ApiStudentControllerTest {

    @Autowired
    private TestSupport support;
    @Autowired
    private ApiTestSupport api;

    @Test
    void examNotVisibleFromOtherClassroomReturns404() throws Exception {
        User teacher = support.createUser("Teacher A", "teacher.vis@test.com", User.ROLE_TEACHER, "teacherpass123", true);
        User student = support.createUser("Student A", "student.vis@test.com", User.ROLE_STUDENT, "studentpass123", true);
        Classroom classroomA = support.createClassroom(teacher, "Classroom A", "CODEAAA");
        Classroom classroomB = support.createClassroom(teacher, "Classroom B", "CODEBBB");
        support.enroll(classroomB, student); // student is in B, not A

        Examination exam = support.createExam(teacher, "Physics Midterm", Examination.EXAM_PUBLISHED, 30, BigDecimal.ZERO);
        support.attachClassroom(exam, classroomA);

        ApiTestSupport.AuthedSession session = api.login("student.vis@test.com", "studentpass123");
        api.get("/api/student/exams/" + exam.getId(), session).andExpect(status().isNotFound());
    }

    @Test
    void examDetailNeverLeaksIsCorrectAndHidesAnswersWhenNoAttempt() throws Exception {
        User teacher = support.createUser("Teacher B", "teacher.leak@test.com", User.ROLE_TEACHER, "teacherpass123", true);
        User student = support.createUser("Student B", "student.leak@test.com", User.ROLE_STUDENT, "studentpass123", true);
        Classroom classroom = support.createClassroom(teacher, "Classroom L", "CODELLL");
        support.enroll(classroom, student);

        Examination exam = support.createExam(teacher, "Chemistry Quiz", Examination.EXAM_PUBLISHED, 30, BigDecimal.ZERO);
        support.attachClassroom(exam, classroom);
        support.addQuestion(exam, "What is H2O?", BigDecimal.valueOf(2), 0, "Water", "Salt");

        ApiTestSupport.AuthedSession session = api.login("student.leak@test.com", "studentpass123");
        api.get("/api/student/exams/" + exam.getId(), session)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.questions[0].options[0]", not(hasKey("correct"))))
                .andExpect(jsonPath("$.questions[0].options[0]", not(hasKey("is_correct"))))
                .andExpect(jsonPath("$.answers").doesNotExist());
    }

    @Test
    void scoreHiddenUntilResultsReleasedThenVisible() throws Exception {
        User teacher = support.createUser("Teacher C", "teacher.score@test.com", User.ROLE_TEACHER, "teacherpass123", true);
        User student = support.createUser("Student C", "student.score@test.com", User.ROLE_STUDENT, "studentpass123", true);
        Classroom classroom = support.createClassroom(teacher, "Classroom S", "CODESSS");
        support.enroll(classroom, student);

        Examination exam = support.createExam(teacher, "Manual Release Exam", Examination.EXAM_PUBLISHED, 30, BigDecimal.ZERO);
        exam.setResultVisibility(Examination.RESULT_MANUAL);
        exam.setResultsReleased(false);
        support.attachClassroom(exam, classroom);
        support.addQuestion(exam, "2+2=?", BigDecimal.valueOf(5), 0, "4", "5");

        ApiTestSupport.AuthedSession session = api.login("student.score@test.com", "studentpass123");
        api.post("/api/student/exams/" + exam.getId() + "/start", session).andExpect(status().isCreated());
        api.post("/api/student/exams/" + exam.getId() + "/attempt/submit", session).andExpect(status().isOk());

        api.get("/api/student/exams/" + exam.getId() + "/result", session)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.visible").value(false))
                .andExpect(jsonPath("$.attempt.score").doesNotExist());

        ApiTestSupport.AuthedSession teacherSession = api.login("teacher.score@test.com", "teacherpass123");
        api.post("/api/teacher/exams/" + exam.getId() + "/release-results", teacherSession).andExpect(status().isOk());

        api.get("/api/student/exams/" + exam.getId() + "/result", session)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.visible").value(true))
                .andExpect(jsonPath("$.attempt.score").exists());
    }

    @Test
    void saveAnswerRejectsOptionFromAnotherQuestion() throws Exception {
        User teacher = support.createUser("Teacher D", "teacher.opt@test.com", User.ROLE_TEACHER, "teacherpass123", true);
        User student = support.createUser("Student D", "student.opt@test.com", User.ROLE_STUDENT, "studentpass123", true);
        Classroom classroom = support.createClassroom(teacher, "Classroom O", "CODEOOO");
        support.enroll(classroom, student);

        Examination exam = support.createExam(teacher, "Options Exam", Examination.EXAM_PUBLISHED, 30, BigDecimal.ZERO);
        support.attachClassroom(exam, classroom);
        Question q1 = support.addQuestion(exam, "Q1", BigDecimal.ONE, 0, "A1", "B1");
        Question q2 = support.addQuestion(exam, "Q2", BigDecimal.ONE, 0, "A2", "B2");
        Long foreignOptionId = q2.getOptions().get(0).getId();

        ApiTestSupport.AuthedSession session = api.login("student.opt@test.com", "studentpass123");
        api.post("/api/student/exams/" + exam.getId() + "/start", session).andExpect(status().isCreated());

        api.postJson("/api/student/exams/" + exam.getId() + "/attempt/answer",
                        Map.of("question_id", q1.getId(), "option_id", foreignOptionId), session)
                .andExpect(status().isBadRequest());
    }

    @Test
    void submitIsIdempotent() throws Exception {
        User teacher = support.createUser("Teacher E", "teacher.idem@test.com", User.ROLE_TEACHER, "teacherpass123", true);
        User student = support.createUser("Student E", "student.idem@test.com", User.ROLE_STUDENT, "studentpass123", true);
        Classroom classroom = support.createClassroom(teacher, "Classroom I", "CODEIII");
        support.enroll(classroom, student);

        Examination exam = support.createExam(teacher, "Idempotent Exam", Examination.EXAM_PUBLISHED, 30, BigDecimal.ZERO);
        support.attachClassroom(exam, classroom);
        support.addQuestion(exam, "Q1", BigDecimal.ONE, 0, "A", "B");

        ApiTestSupport.AuthedSession session = api.login("student.idem@test.com", "studentpass123");
        api.post("/api/student/exams/" + exam.getId() + "/start", session).andExpect(status().isCreated());

        String first = api.post("/api/student/exams/" + exam.getId() + "/attempt/submit", session)
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String second = api.post("/api/student/exams/" + exam.getId() + "/attempt/submit", session)
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        assertTrue(first.contains("\"status\":\"submitted\""));
        assertTrue(second.contains("\"status\":\"submitted\""));
    }

    @Test
    void attemptStatusEndpointReturnsExpectedShape() throws Exception {
        User teacher = support.createUser("Teacher F", "teacher.status@test.com", User.ROLE_TEACHER, "teacherpass123", true);
        User student = support.createUser("Student F", "student.status@test.com", User.ROLE_STUDENT, "studentpass123", true);
        Classroom classroom = support.createClassroom(teacher, "Classroom St", "CODESTT");
        support.enroll(classroom, student);

        Examination exam = support.createExam(teacher, "Status Exam", Examination.EXAM_PUBLISHED, 30, BigDecimal.ZERO);
        support.attachClassroom(exam, classroom);
        support.addQuestion(exam, "Q1", BigDecimal.ONE, 0, "A", "B");

        ApiTestSupport.AuthedSession session = api.login("student.status@test.com", "studentpass123");
        api.post("/api/student/exams/" + exam.getId() + "/start", session).andExpect(status().isCreated());

        api.get("/api/student/exams/" + exam.getId() + "/attempt/status", session)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("in_progress"))
                .andExpect(jsonPath("$.deadlineAt").exists())
                .andExpect(jsonPath("$.serverTime").exists())
                .andExpect(jsonPath("$.answeredCount").value(0));
    }
}
