package com.kyro.web.api;

import com.kyro.model.Classroom;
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

import java.util.HashMap;
import java.util.Map;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class ApiTeacherExamControllerTest {

    @Autowired
    private TestSupport support;
    @Autowired
    private ApiTestSupport api;

    private Map<String, Object> baseForm(String title) {
        Map<String, Object> form = new HashMap<>();
        form.put("title", title);
        form.put("startsAt", "2027-01-01T10:00");
        form.put("endsAt", "2027-01-01T12:00");
        form.put("durationMinutes", 60);
        form.put("passingMarks", 5);
        form.put("resultVisibility", "immediate");
        return form;
    }

    @Test
    void createExamRejectsClassroomOwnedByAnotherTeacher() throws Exception {
        User teacherA = support.createUser("Teacher Own A", "teacher.own.a@test.com", User.ROLE_TEACHER, "teacherpass123", true);
        User teacherB = support.createUser("Teacher Own B", "teacher.own.b@test.com", User.ROLE_TEACHER, "teacherpass123", true);
        Classroom classroomOfB = support.createClassroom(teacherB, "B's Classroom", "CODEOWN1");

        ApiTestSupport.AuthedSession sessionA = api.login("teacher.own.a@test.com", "teacherpass123");
        Map<String, Object> form = baseForm("Hijack Attempt");
        form.put("classroomId", classroomOfB.getId());

        api.postJson("/api/teacher/exams", form, sessionA).andExpect(status().isBadRequest());
    }

    @Test
    void createExamAcceptsOwnClassroom() throws Exception {
        User teacher = support.createUser("Teacher Own C", "teacher.own.c@test.com", User.ROLE_TEACHER, "teacherpass123", true);
        Classroom own = support.createClassroom(teacher, "My Classroom", "CODEOWN2");

        ApiTestSupport.AuthedSession session = api.login("teacher.own.c@test.com", "teacherpass123");
        Map<String, Object> form = baseForm("Legit Exam");
        form.put("classroomId", own.getId());

        api.postJson("/api/teacher/exams", form, session)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.classroomId").value(own.getId()));
    }

    @Test
    void createExamWithUnparsableDateReturns400NotServerError() throws Exception {
        User teacher = support.createUser("Teacher Date", "teacher.date@test.com", User.ROLE_TEACHER, "teacherpass123", true);
        ApiTestSupport.AuthedSession session = api.login("teacher.date@test.com", "teacherpass123");

        Map<String, Object> form = baseForm("Bad Date Exam");
        form.put("startsAt", "not-a-date");

        api.postJson("/api/teacher/exams", form, session).andExpect(status().isBadRequest());
    }

    @Test
    void createExamAcceptsIsoLocalDateTimeWithSeconds() throws Exception {
        User teacher = support.createUser("Teacher Iso", "teacher.iso@test.com", User.ROLE_TEACHER, "teacherpass123", true);
        ApiTestSupport.AuthedSession session = api.login("teacher.iso@test.com", "teacherpass123");

        Map<String, Object> form = baseForm("Iso Exam");
        form.put("startsAt", "2027-02-01T10:00:00");
        form.put("endsAt", "2027-02-01T12:00:00");

        api.postJson("/api/teacher/exams", form, session).andExpect(status().isCreated());
    }

    @Test
    void dtoExamIncludesRichFields() throws Exception {
        User teacher = support.createUser("Teacher Rich", "teacher.rich@test.com", User.ROLE_TEACHER, "teacherpass123", true);
        Examination exam = support.createExam(teacher, "Rich Exam", Examination.EXAM_DRAFT, 45, java.math.BigDecimal.TEN);

        ApiTestSupport.AuthedSession session = api.login("teacher.rich@test.com", "teacherpass123");
        api.get("/api/teacher/exams/" + exam.getId(), session)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.description").exists())
                .andExpect(jsonPath("$.subject").exists())
                .andExpect(jsonPath("$.durationMinutes").value(45))
                .andExpect(jsonPath("$.negativeMarkingEnabled").exists())
                .andExpect(jsonPath("$.resultVisibility").exists())
                .andExpect(jsonPath("$.resultsReleased").exists())
                .andExpect(jsonPath("$.questionsCount").value(0));
    }
}
