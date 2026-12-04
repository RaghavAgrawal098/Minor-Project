package com.kyro.auth;

import com.kyro.admin.Institution;
import com.kyro.admin.InviteCode;
import com.kyro.admin.InviteCodeRepository;
import com.kyro.common.Texts;
import com.kyro.support.ApiClient;
import com.kyro.support.Fixtures;
import com.kyro.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class RegistrationAndRecoveryTest extends IntegrationTest {

    @Autowired UserRepository users;
    @Autowired InviteCodeRepository inviteCodes;
    @Autowired EmailVerificationTokenRepository verifyTokens;
    @Autowired PasswordResetTokenRepository resetTokens;

    static final String PW = "a-very-good-passphrase-7";

    Map<String, Object> reg(String email, String code) {
        Map<String, Object> m = new HashMap<>();
        m.put("name", "New Person");
        m.put("email", email);
        m.put("password", PW);
        m.put("confirmPassword", PW);
        m.put("inviteCode", code);
        return m;
    }

    String email() { return "new" + Fixtures.next() + "@example.test"; }

    @Test
    void wrongInviteCodeIsRejected() throws Exception {
        client().post("/api/auth/register", reg(email(), "S-NOPE")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.inviteCode").exists());
    }

    @Test
    void studentMustVerifyEmailBeforeLogin() throws Exception {
        Institution i = fx.institution();
        InviteCode code = fx.invite(i, User.ROLE_STUDENT);
        String email = email();
        client().post("/api/auth/register", reg(email, code.getCode())).andExpect(status().isCreated());
        User u = users.findByEmailIgnoreCase(email).orElseThrow();
        assertThat(u.getInstitutionId()).isEqualTo(i.getId());
        assertThat(u.getRole()).isEqualTo(User.ROLE_STUDENT);

        client().post("/api/auth/login", Map.of("email", email, "password", PW)).andExpect(status().isForbidden());
        String token = mailbox.lastToken(email);
        client().post("/api/auth/verify-email", Map.of("token", token)).andExpect(status().isOk());
        client().post("/api/auth/verify-email", Map.of("token", token)).andExpect(status().isBadRequest()); // single use
        client().login(email, PW);
        assertThat(inviteCodes.findById(code.getId()).orElseThrow().getUseCount()).isEqualTo(1);
    }

    @Test
    void roleComesFromInviteCodeNotFromRequest() throws Exception {
        Institution i = fx.institution();
        InviteCode code = fx.invite(i, User.ROLE_STUDENT);
        Map<String, Object> body = reg(email(), code.getCode());
        body.put("role", "admin");
        client().post("/api/auth/register", body).andExpect(status().isCreated());
        assertThat(users.findByEmailIgnoreCase((String) body.get("email")).orElseThrow().getRole()).isEqualTo(User.ROLE_STUDENT);
    }

    @Test
    void teacherNeedsApprovalAndPendingTeacherCannotCreateExams() throws Exception {
        Institution i = fx.institution();
        User admin = fx.admin(i);
        String email = email();
        client().post("/api/auth/register", reg(email, fx.invite(i, User.ROLE_TEACHER).getCode())).andExpect(status().isCreated());
        client().post("/api/auth/verify-email", Map.of("token", mailbox.lastToken(email))).andExpect(status().isOk());
        assertThat(mailbox.to(admin.getEmail())).isNotEmpty(); // admin told about the pending teacher

        ApiClient pending = client();
        pending.post("/api/auth/login", Map.of("email", email, "password", PW))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("approval")));
        pending.post("/api/teacher/exams", Map.of("title", "Nope")).andExpect(status().isUnauthorized());

        User t = users.findByEmailIgnoreCase(email).orElseThrow();
        login(admin.getEmail()).post("/api/admin/users/" + t.getId() + "/approve").andExpect(status().isOk());
        ApiClient approved = client();
        approved.login(email, PW);
        approved.post("/api/teacher/classrooms", Map.of("name", "Now allowed")).andExpect(status().isCreated());
    }

    @Test
    void registeringAnExistingEmailLooksIdenticalAndCreatesNothing() throws Exception {
        Institution i = fx.institution();
        User existing = fx.student(i);
        String message = ApiClient.body(client().post("/api/auth/register", reg(existing.getEmail(), fx.invite(i, User.ROLE_STUDENT).getCode()))
                .andExpect(status().isCreated())).get("message").asText();
        assertThat(message).isEqualTo(AuthService.REGISTER_MESSAGE);
        assertThat(mailbox.to(existing.getEmail()).get(0).subject()).contains("sign-up attempt");
    }

    @Test
    void exhaustedOrDisabledInviteCodesAreRejected() throws Exception {
        Institution i = fx.institution();
        InviteCode c = fx.invite(i, User.ROLE_STUDENT);
        c.setMaxUses(1);
        inviteCodes.save(c);
        client().post("/api/auth/register", reg(email(), c.getCode())).andExpect(status().isCreated());
        client().post("/api/auth/register", reg(email(), c.getCode())).andExpect(status().isBadRequest());
        InviteCode d = fx.invite(i, User.ROLE_STUDENT);
        d.setActive(false);
        inviteCodes.save(d);
        client().post("/api/auth/register", reg(email(), d.getCode())).andExpect(status().isBadRequest());
    }

    @Test
    void weakPasswordIsRejected() throws Exception {
        Institution i = fx.institution();
        Map<String, Object> body = reg(email(), fx.invite(i, User.ROLE_STUDENT).getCode());
        body.put("password", "short1");
        body.put("confirmPassword", "short1");
        client().post("/api/auth/register", body).andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors.password").exists());
    }

    @Test
    void expiredVerificationTokenIsRejected() throws Exception {
        Institution i = fx.institution();
        String email = email();
        client().post("/api/auth/register", reg(email, fx.invite(i, User.ROLE_STUDENT).getCode()));
        String token = mailbox.lastToken(email);
        var t = verifyTokens.findByTokenHash(Texts.sha256Hex(token)).orElseThrow();
        t.setExpiresAt(OffsetDateTime.now(ZoneOffset.UTC).minusMinutes(1));
        verifyTokens.save(t);
        client().post("/api/auth/verify-email", Map.of("token", token)).andExpect(status().isBadRequest());
    }

    @Test
    void forgotPasswordIsGenericAndResetIsSingleUseAndRevokesSessions() throws Exception {
        Institution i = fx.institution();
        User u = fx.student(i);
        ApiClient oldSession = login(u.getEmail());

        String unknown = ApiClient.body(client().post("/api/auth/forgot-password", Map.of("email", "ghost@example.test"))).get("message").asText();
        String known = ApiClient.body(client().post("/api/auth/forgot-password", Map.of("email", u.getEmail()))).get("message").asText();
        assertThat(unknown).isEqualTo(known).isEqualTo(AuthService.FORGOT_MESSAGE);
        assertThat(mailbox.to("ghost@example.test")).isEmpty();

        String token = mailbox.lastToken(u.getEmail());
        client().post("/api/auth/reset-password", Map.of("token", token, "password", "brand-new-passphrase-9")).andExpect(status().isOk());
        client().post("/api/auth/reset-password", Map.of("token", token, "password", "another-passphrase-10")).andExpect(status().isBadRequest());
        client().post("/api/auth/login", Map.of("email", u.getEmail(), "password", Fixtures.PASSWORD)).andExpect(status().isBadRequest());
        client().login(u.getEmail(), "brand-new-passphrase-9");
        oldSession.get("/api/auth/me").andExpect(status().isUnauthorized());
    }

    @Test
    void expiredResetTokenIsRejected() throws Exception {
        Institution i = fx.institution();
        User u = fx.student(i);
        client().post("/api/auth/forgot-password", Map.of("email", u.getEmail()));
        String token = mailbox.lastToken(u.getEmail());
        var t = resetTokens.findByTokenHash(Texts.sha256Hex(token)).orElseThrow();
        t.setExpiresAt(OffsetDateTime.now(ZoneOffset.UTC).minusSeconds(1));
        resetTokens.save(t);
        client().post("/api/auth/reset-password", Map.of("token", token, "password", "brand-new-passphrase-9")).andExpect(status().isBadRequest());
    }

    @Test
    void lockoutAppliesEquallyToKnownAndUnknownEmails() throws Exception {
        Institution i = fx.institution();
        User u = fx.student(i);
        for (String email : new String[]{u.getEmail(), "unknown" + Fixtures.next() + "@example.test"}) {
            for (int n = 0; n < LockoutService.FREE_FAILURES; n++) {
                client().post("/api/auth/login", Map.of("email", email, "password", "wrong-password-x1")).andExpect(status().isBadRequest());
            }
            client().post("/api/auth/login", Map.of("email", email, "password", "wrong-password-x1")).andExpect(status().isTooManyRequests());
        }
        // Even the right password is refused while locked.
        client().post("/api/auth/login", Map.of("email", u.getEmail(), "password", Fixtures.PASSWORD)).andExpect(status().isTooManyRequests());
    }
}
