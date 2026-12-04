package com.kyro.security;

import com.kyro.admin.Institution;
import com.kyro.auth.User;
import com.kyro.classroom.Classroom;
import com.kyro.exam.Examination;
import com.kyro.exam.Question;
import com.kyro.support.ApiClient;
import com.kyro.support.IntegrationTest;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Phase 2 gate: a teacher/admin of institution A can never read or modify anything of institution B,
 * and a student can never read another student's attempt. Every cross-tenant access is a 404 (no existence leak).
 */
class TenantIsolationTest extends IntegrationTest {

    @Test
    void teacherOfAcannotTouchExamsOfB() throws Exception {
        Institution a = fx.institution(), b = fx.institution();
        User tb = fx.teacher(b);
        Examination eb = fx.exam(tb, fx.classroom(tb), Examination.DRAFT);
        Question qb = fx.mcq(eb, BigDecimal.ONE, 0, "x", "y");
        ApiClient ta = login(fx.teacher(a).getEmail());
        String base = "/api/teacher/exams/" + eb.getId();
        ta.get(base).andExpect(status().isNotFound());
        ta.get(base + "/questions").andExpect(status().isNotFound());
        ta.get(base + "/results").andExpect(status().isNotFound());
        ta.post(base + "/publish").andExpect(status().isNotFound());
        ta.post(base + "/close").andExpect(status().isNotFound());
        ta.post(base + "/release-results").andExpect(status().isNotFound());
        ta.post(base + "/questions", Map.of("text", "evil", "marks", 1, "options", List.of(Map.of("text", "a", "correct", true), Map.of("text", "b", "correct", false))))
                .andExpect(status().isNotFound());
        ta.delete(base + "/questions/" + qb.getId()).andExpect(status().isNotFound());
        ta.get("/api/teacher/exams").andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void adminOfAcannotTouchExamsClassroomsOrUsersOfB() throws Exception {
        Institution a = fx.institution(), b = fx.institution();
        User tb = fx.teacher(b), sb = fx.student(b);
        Classroom cb = fx.classroom(tb);
        Examination eb = fx.exam(tb, cb, Examination.PUBLISHED);
        ApiClient aa = login(fx.admin(a).getEmail());
        aa.get("/api/teacher/exams/" + eb.getId()).andExpect(status().isNotFound());
        aa.get("/api/teacher/classrooms/" + cb.getId()).andExpect(status().isNotFound());
        aa.post("/api/teacher/classrooms/" + cb.getId() + "/archive").andExpect(status().isNotFound());
        aa.post("/api/admin/users/" + tb.getId() + "/deactivate").andExpect(status().isNotFound());
        aa.put("/api/admin/users/" + sb.getId() + "/role", Map.of("role", "admin")).andExpect(status().isNotFound());
        aa.post("/api/admin/users/" + sb.getId() + "/force-password-reset").andExpect(status().isNotFound());
        aa.post("/api/admin/users/" + sb.getId() + "/biometric-data/delete").andExpect(status().isNotFound());
        aa.get("/api/admin/users?q=" + sb.getEmail()).andExpect(jsonPath("$.totalElements").value(0));
        aa.get("/api/admin/audit-logs?subjectType=examination").andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void teacherCannotEnrolAStudentOfAnotherInstitution() throws Exception {
        Institution a = fx.institution(), b = fx.institution();
        User ta = fx.teacher(a);
        Classroom ca = fx.classroom(ta);
        User sb = fx.student(b);
        login(ta.getEmail()).post("/api/teacher/classrooms/" + ca.getId() + "/students", Map.of("email", sb.getEmail())).andExpect(status().isNotFound());
    }

    @Test
    void studentOfBcannotSeeOrStartExamOfA() throws Exception {
        Institution a = fx.institution(), b = fx.institution();
        User ta = fx.teacher(a);
        Examination ea = fx.exam(ta, null, Examination.PUBLISHED); // institution-wide exam in A
        fx.mcq(ea, BigDecimal.ONE, 0, "x", "y");
        ApiClient sb = login(fx.student(b).getEmail());
        sb.get("/api/student/exams/" + ea.getId()).andExpect(status().isNotFound());
        sb.post("/api/student/exams/" + ea.getId() + "/start").andExpect(status().isNotFound());
        sb.get("/api/student/exams").andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void studentCannotReadAnotherStudentsAttempt() throws Exception {
        Institution a = fx.institution();
        User t = fx.teacher(a);
        Classroom c = fx.classroom(t);
        User s1 = fx.student(a), s2 = fx.student(a);
        fx.enroll(c, s1);
        fx.enroll(c, s2);
        Examination e = fx.exam(t, c, Examination.PUBLISHED);
        fx.mcq(e, BigDecimal.ONE, 0, "x", "y");
        ApiClient c1 = login(s1.getEmail());
        c1.post("/api/student/exams/" + e.getId() + "/start").andExpect(status().isOk());
        c1.post("/api/student/exams/" + e.getId() + "/attempt/submit").andExpect(status().isOk());
        ApiClient c2 = login(s2.getEmail());
        // s2 has no attempt: every attempt-scoped endpoint is resolved for the caller only.
        c2.get("/api/student/exams/" + e.getId() + "/result").andExpect(status().isNotFound());
        c2.get("/api/student/exams/" + e.getId() + "/attempt/status").andExpect(status().isNotFound());
        c2.get("/api/teacher/exams/" + e.getId() + "/results").andExpect(status().isForbidden());
    }

    @Test
    void anonymousCannotReachAnyRoleApi() throws Exception {
        for (String p : List.of("/api/student/exams", "/api/teacher/exams", "/api/teacher/classrooms", "/api/admin/users", "/api/profile")) {
            client().get(p).andExpect(status().isUnauthorized());
        }
    }
}
