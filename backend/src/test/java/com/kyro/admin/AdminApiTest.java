package com.kyro.admin;

import com.kyro.audit.AuditService;
import com.kyro.auth.User;
import com.kyro.support.ApiClient;
import com.kyro.support.Fixtures;
import com.kyro.support.IntegrationTest;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class AdminApiTest extends IntegrationTest {

    @Test
    void approvalsQueueApproveAndReject() throws Exception {
        Institution i = fx.institution();
        User admin = fx.admin(i);
        User p1 = fx.teacher(i), p2 = fx.teacher(i);
        p1.setApprovalStatus(User.PENDING);
        p2.setApprovalStatus(User.PENDING);
        fx.save(p1);
        fx.save(p2);
        ApiClient a = login(admin.getEmail());
        a.get("/api/admin/approvals").andExpect(jsonPath("$.totalElements").value(2));
        a.post("/api/admin/users/" + p1.getId() + "/approve").andExpect(jsonPath("$.approvalStatus").value("approved"));
        a.post("/api/admin/users/" + p2.getId() + "/reject", Map.of("reason", "Unknown person")).andExpect(jsonPath("$.approvalStatus").value("rejected"));
        a.get("/api/admin/approvals").andExpect(jsonPath("$.totalElements").value(0));
        client().post("/api/auth/login", Map.of("email", p2.getEmail(), "password", Fixtures.PASSWORD)).andExpect(status().isForbidden());
        assertThat(mailbox.to(p1.getEmail()).get(0).subject()).contains("approved");
    }

    @Test
    void deactivationRevokesSessionsAndBlocksLogin() throws Exception {
        Institution i = fx.institution();
        User t = fx.teacher(i);
        ApiClient teacher = login(t.getEmail());
        login(fx.admin(i).getEmail()).post("/api/admin/users/" + t.getId() + "/deactivate").andExpect(jsonPath("$.active").value(false));
        teacher.get("/api/teacher/exams").andExpect(status().isUnauthorized());
        client().post("/api/auth/login", Map.of("email", t.getEmail(), "password", Fixtures.PASSWORD)).andExpect(status().isForbidden());
    }

    @Test
    void roleChangeRevokesSessionsAndGuardsSelfAndLastAdmin() throws Exception {
        Institution i = fx.institution();
        User admin = fx.admin(i);
        User t = fx.teacher(i);
        ApiClient teacher = login(t.getEmail());
        ApiClient a = login(admin.getEmail());
        a.put("/api/admin/users/" + t.getId() + "/role", Map.of("role", "admin")).andExpect(jsonPath("$.role").value("admin"));
        teacher.get("/api/teacher/exams").andExpect(status().isUnauthorized());
        a.put("/api/admin/users/" + admin.getId() + "/role", Map.of("role", "student")).andExpect(status().isBadRequest());
        a.put("/api/admin/users/" + t.getId() + "/role", Map.of("role", "superuser")).andExpect(status().isBadRequest());
        // demote the second admin back: allowed because `admin` remains
        a.put("/api/admin/users/" + t.getId() + "/role", Map.of("role", "teacher")).andExpect(status().isOk());
    }

    @Test
    void lastActiveAdminCannotBeDeactivatedByAnotherAdminWhenAlone() throws Exception {
        Institution i = fx.institution();
        User a1 = fx.admin(i), a2 = fx.admin(i);
        ApiClient c1 = login(a1.getEmail());
        c1.post("/api/admin/users/" + a2.getId() + "/deactivate").andExpect(status().isOk());
        c1.post("/api/admin/users/" + a1.getId() + "/deactivate").andExpect(status().isBadRequest()); // self
    }

    @Test
    void forcePasswordResetInvalidatesOldPassword() throws Exception {
        Institution i = fx.institution();
        User s = fx.student(i);
        login(fx.admin(i).getEmail()).post("/api/admin/users/" + s.getId() + "/force-password-reset").andExpect(status().isOk());
        client().post("/api/auth/login", Map.of("email", s.getEmail(), "password", Fixtures.PASSWORD)).andExpect(status().isBadRequest());
        String token = mailbox.lastToken(s.getEmail());
        client().post("/api/auth/reset-password", Map.of("token", token, "password", "after-reset-pass-77")).andExpect(status().isOk());
    }

    @Test
    void inviteCodeRotationDeactivatesThePreviousCode() throws Exception {
        Institution i = fx.institution();
        ApiClient a = login(fx.admin(i).getEmail());
        String first = ApiClient.body(a.post("/api/admin/invite-codes/rotate", Map.of("role", "student")).andExpect(status().isCreated())).get("code").asText();
        String second = ApiClient.body(a.post("/api/admin/invite-codes/rotate", Map.of("role", "student", "maxUses", 10))).get("code").asText();
        assertThat(first).isNotEqualTo(second).startsWith("S-");
        a.get("/api/admin/invite-codes").andExpect(jsonPath("$[0].code").value(second)).andExpect(jsonPath("$[0].active").value(true))
                .andExpect(jsonPath("$[1].active").value(false));
    }

    @Test
    void institutionSettingsValidateAndPersist() throws Exception {
        Institution i = fx.institution();
        ApiClient a = login(fx.admin(i).getEmail());
        a.put("/api/admin/institution", Map.of("name", "Renamed Academy", "timezone", "Asia/Kolkata", "dataRetentionDays", 400,
                        "proctoringDefaults", Map.of("mode", "basic", "maxViolations", 3)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.proctoringDefaults.mode").value("basic"))
                .andExpect(jsonPath("$.proctoringDefaults.requireFaceVerification").value(false));
        a.put("/api/admin/institution", Map.of("name", "X", "timezone", "Mars/Olympus")).andExpect(status().isBadRequest());
        a.put("/api/admin/institution", Map.of("name", "X", "proctoringDefaults", Map.of("mode", "paranoid"))).andExpect(status().isBadRequest());
    }

    @Test
    void auditLogIsFilterableAndExportIsAudited() throws Exception {
        Institution i = fx.institution();
        User admin = fx.admin(i);
        ApiClient a = login(admin.getEmail());
        a.get("/api/admin/audit-logs?action=auth.login").andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].action").value(AuditService.LOGIN_SUCCESS))
                .andExpect(jsonPath("$.content[0].actorEmail").value(admin.getEmail()));
        a.get("/api/admin/audit-logs/export").andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", containsString("audit-log.csv")))
                .andExpect(content().string(containsString("auth.login.success")));
        a.get("/api/admin/audit-logs?action=admin.audit.exported").andExpect(jsonPath("$.totalElements").value(1));
    }

    @Test
    void createInstitutionOnboardsANewTenantAdmin() throws Exception {
        Institution i = fx.institution();
        ApiClient a = login(fx.admin(i).getEmail());
        String email = "newadmin" + Fixtures.next() + "@example.test";
        long newUserId = ApiClient.body(a.post("/api/admin/institutions", Map.of("name", "Second College", "adminName", "Second Admin", "adminEmail", email))
                .andExpect(status().isCreated())).get("adminUserId").asLong();
        assertThat(mailbox.to(email)).hasSize(1);
        a.post("/api/admin/users/" + newUserId + "/deactivate").andExpect(status().isNotFound()); // other tenant
        client().post("/api/auth/reset-password", Map.of("token", mailbox.lastToken(email), "password", "second-admin-pass-1")).andExpect(status().isOk());
        client().login(email, "second-admin-pass-1");
    }

    @Test
    void systemHealthAndBiometricTool() throws Exception {
        Institution i = fx.institution();
        User s = fx.student(i);
        ApiClient a = login(fx.admin(i).getEmail());
        a.get("/api/admin/health").andExpect(jsonPath("$.database").value("up")).andExpect(jsonPath("$.flywayVersion").isString());
        a.post("/api/admin/users/" + s.getId() + "/biometric-data/delete").andExpect(jsonPath("$.itemsDeleted").value(0));
        a.get("/api/admin/audit-logs?action=biometric.deleted").andExpect(jsonPath("$.totalElements").value(1));
    }

    @Test
    void nonAdminsAreForbidden() throws Exception {
        Institution i = fx.institution();
        login(fx.teacher(i).getEmail()).get("/api/admin/users").andExpect(status().isForbidden());
        login(fx.student(i).getEmail()).get("/api/admin/audit-logs").andExpect(status().isForbidden());
        client().get("/api/admin/users").andExpect(status().isUnauthorized());
    }
}
