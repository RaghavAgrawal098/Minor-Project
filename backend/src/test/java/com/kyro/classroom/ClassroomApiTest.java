package com.kyro.classroom;

import com.kyro.admin.Institution;
import com.kyro.audit.AuditLogRepository;
import com.kyro.audit.AuditService;
import com.kyro.auth.User;
import com.kyro.support.ApiClient;
import com.kyro.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.nio.charset.StandardCharsets;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class ClassroomApiTest extends IntegrationTest {

    @Autowired AuditLogRepository auditLogs;

    @Test
    void createJoinAndListAsStudent() throws Exception {
        Institution i = fx.institution();
        User t = fx.teacher(i), s = fx.student(i);
        ApiClient tc = login(t.getEmail());
        String code = ApiClient.body(tc.post("/api/teacher/classrooms", Map.of("name", "Physics", "subject", "Sci"))
                .andExpect(status().isCreated())).get("joinCode").asText();
        ApiClient sc = login(s.getEmail());
        sc.post("/api/student/classrooms/join/" + code.toLowerCase()).andExpect(status().isOk()).andExpect(jsonPath("$.joined").value(true));
        sc.get("/api/student/classrooms").andExpect(jsonPath("$[0].name").value("Physics"));
        tc.get("/api/teacher/classrooms").andExpect(jsonPath("$.content[0].studentCount").value(1));
    }

    @Test
    void joinCodeFromAnotherInstitutionIsNotFound() throws Exception {
        Institution a = fx.institution(), b = fx.institution();
        Classroom c = fx.classroom(fx.teacher(a));
        login(fx.student(b).getEmail()).post("/api/student/classrooms/join/" + c.getJoinCode()).andExpect(status().isNotFound());
    }

    @Test
    void archivedClassroomCannotBeJoined() throws Exception {
        Institution i = fx.institution();
        User t = fx.teacher(i);
        Classroom c = fx.classroom(t);
        login(t.getEmail()).post("/api/teacher/classrooms/" + c.getId() + "/archive").andExpect(jsonPath("$.active").value(false));
        login(fx.student(i).getEmail()).post("/api/student/classrooms/join/" + c.getJoinCode()).andExpect(status().isBadRequest());
    }

    @Test
    void bulkCsvAddWritesExactlyOneAuditRow() throws Exception {
        Institution i = fx.institution();
        User t = fx.teacher(i), s1 = fx.student(i), s2 = fx.student(i);
        Classroom c = fx.classroom(t);
        fx.enroll(c, s2);
        String csv = "email\n" + s1.getEmail() + "\n" + s2.getEmail() + "\nunknown@example.test\nnot-an-email\n";
        login(t.getEmail()).upload("/api/teacher/classrooms/" + c.getId() + "/bulk-add", "roster.csv", "text/csv", csv.getBytes(StandardCharsets.UTF_8))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.addedCount").value(1))
                .andExpect(jsonPath("$.alreadyMembers[0]").value(s2.getEmail()))
                .andExpect(jsonPath("$.unmatchedEmails[0]").value("unknown@example.test"))
                .andExpect(jsonPath("$.invalidRows.length()").value(1));
        assertThat(auditLogs.countByActionAndSubjectId(AuditService.CLASSROOM_STUDENTS_IMPORTED, c.getId())).isEqualTo(1);
    }

    @Test
    void binaryFileIsRejectedAsCsv() throws Exception {
        Institution i = fx.institution();
        User t = fx.teacher(i);
        Classroom c = fx.classroom(t);
        login(t.getEmail()).upload("/api/teacher/classrooms/" + c.getId() + "/bulk-add", "roster.csv", "text/csv", new byte[]{1, 0, 2, 0})
                .andExpect(status().isBadRequest());
    }

    @Test
    void teacherCannotManageAnotherTeachersClassroom() throws Exception {
        Institution i = fx.institution();
        Classroom c = fx.classroom(fx.teacher(i));
        ApiClient other = login(fx.teacher(i).getEmail());
        other.get("/api/teacher/classrooms/" + c.getId()).andExpect(status().isNotFound());
        other.post("/api/teacher/classrooms/" + c.getId() + "/regenerate-code").andExpect(status().isNotFound());
    }
}
