package com.kyro.exam;

import com.kyro.admin.Institution;
import com.kyro.auth.User;
import com.kyro.classroom.Classroom;
import com.kyro.support.ApiClient;
import com.kyro.support.IntegrationTest;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class TeacherExamApiTest extends IntegrationTest {

    static Map<String, Object> examBody(Long classroomId) {
        OffsetDateTime s = OffsetDateTime.now(ZoneOffset.UTC).plusDays(1);
        Map<String, Object> m = new HashMap<>();
        m.put("title", "Midterm");
        m.put("startsAt", s.toString());
        m.put("endsAt", s.plusHours(2).toString());
        m.put("durationMinutes", 60);
        m.put("passingMarks", 1);
        m.put("resultVisibility", "manual");
        m.put("classroomId", classroomId);
        return m;
    }

    static Map<String, Object> mcq(String text) {
        return Map.of("text", text, "marks", 2, "options", List.of(Map.of("text", "A", "correct", true), Map.of("text", "B", "correct", false)));
    }

    @Test
    void createAddQuestionPublishClose() throws Exception {
        Institution i = fx.institution();
        User t = fx.teacher(i);
        Classroom c = fx.classroom(t);
        ApiClient tc = login(t.getEmail());
        long id = ApiClient.body(tc.post("/api/teacher/exams", examBody(c.getId())).andExpect(status().isCreated())).get("id").asLong();
        tc.post("/api/teacher/exams/" + id + "/publish").andExpect(status().isBadRequest());
        tc.post("/api/teacher/exams/" + id + "/questions", mcq("Q1")).andExpect(status().isCreated());
        tc.get("/api/teacher/exams/" + id).andExpect(jsonPath("$.maxMarks").value(2.0)).andExpect(jsonPath("$.questionsCount").value(1));
        tc.post("/api/teacher/exams/" + id + "/publish").andExpect(status().isOk()).andExpect(jsonPath("$.status").value("published"));
        tc.post("/api/teacher/exams/" + id + "/questions", mcq("late")).andExpect(status().isBadRequest());
        tc.post("/api/teacher/exams/" + id + "/close").andExpect(status().isOk()).andExpect(jsonPath("$.status").value("closed"));
    }

    @Test
    void scheduleValidation() throws Exception {
        Institution i = fx.institution();
        ApiClient tc = login(fx.teacher(i).getEmail());
        Map<String, Object> b = examBody(null);
        b.put("durationMinutes", 500);
        tc.post("/api/teacher/exams", b).andExpect(status().isBadRequest());
        b = examBody(null);
        b.put("endsAt", b.get("startsAt"));
        tc.post("/api/teacher/exams", b).andExpect(status().isBadRequest());
    }

    @Test
    void cannotAttachAnotherTeachersClassroom() throws Exception {
        Institution i = fx.institution();
        User t1 = fx.teacher(i), t2 = fx.teacher(i);
        Classroom foreign = fx.classroom(t2);
        login(t1.getEmail()).post("/api/teacher/exams", examBody(foreign.getId())).andExpect(status().isBadRequest());
    }

    @Test
    void teacherCannotSeeAnotherTeachersExamButAdminCan() throws Exception {
        Institution i = fx.institution();
        User t1 = fx.teacher(i), t2 = fx.teacher(i);
        Examination e = fx.exam(t1, null, Examination.DRAFT);
        login(t2.getEmail()).get("/api/teacher/exams/" + e.getId()).andExpect(status().isNotFound());
        login(fx.admin(i).getEmail()).get("/api/teacher/exams/" + e.getId()).andExpect(status().isOk());
    }

    @Test
    void reorderAndDeleteQuestionsKeepsContiguousOrder() throws Exception {
        Institution i = fx.institution();
        User t = fx.teacher(i);
        Examination e = fx.exam(t, null, Examination.DRAFT);
        Question q1 = fx.mcq(e, BigDecimal.ONE, 0, "a", "b");
        Question q2 = fx.mcq(e, BigDecimal.ONE, 0, "a", "b");
        Question q3 = fx.mcq(e, BigDecimal.ONE, 0, "a", "b");
        ApiClient tc = login(t.getEmail());
        tc.post("/api/teacher/exams/" + e.getId() + "/questions/" + q3.getId() + "/move?direction=up").andExpect(status().isOk());
        tc.get("/api/teacher/exams/" + e.getId() + "/questions").andExpect(jsonPath("$[1].id").value(q3.getId()));
        tc.delete("/api/teacher/exams/" + e.getId() + "/questions/" + q1.getId()).andExpect(status().isNoContent());
        tc.get("/api/teacher/exams/" + e.getId() + "/questions")
                .andExpect(jsonPath("$[0].id").value(q3.getId())).andExpect(jsonPath("$[0].orderIndex").value(0))
                .andExpect(jsonPath("$[1].id").value(q2.getId())).andExpect(jsonPath("$[1].orderIndex").value(1));
    }

    @Test
    void studentCannotUseTeacherEndpoints() throws Exception {
        Institution i = fx.institution();
        login(fx.student(i).getEmail()).get("/api/teacher/exams").andExpect(status().isForbidden());
    }
}
