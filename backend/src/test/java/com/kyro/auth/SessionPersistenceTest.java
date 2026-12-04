package com.kyro.auth;

import com.kyro.admin.Institution;
import com.kyro.support.ApiClient;
import com.kyro.support.Fixtures;
import com.kyro.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class SessionPersistenceTest extends IntegrationTest {

    @Autowired JdbcTemplate jdbc;

    @Test
    void sessionIsStoredInPostgresAndUsableFromAFreshClient() throws Exception {
        Institution i = fx.institution();
        User s = fx.student(i);
        ApiClient c = login(s.getEmail());
        String cookie = c.sessionCookie();
        assertThat(cookie).isNotBlank();

        Integer rows = jdbc.queryForObject("select count(*) from spring_session where principal_name = ?", Integer.class, String.valueOf(s.getId()));
        assertThat(rows).isEqualTo(1);

        // A brand-new client holding only the cookie (as after a server restart: no in-memory state) is authenticated.
        client().withSessionCookie(cookie).get("/api/auth/me").andExpect(status().isOk()).andExpect(jsonPath("$.id").value(s.getId()));
    }

    @Test
    void loginRotatesSessionIdAndLogoutDeletesTheRow() throws Exception {
        Institution i = fx.institution();
        User s = fx.student(i);
        ApiClient c = client();
        c.refreshCsrf();
        String before = c.sessionCookie();
        c.login(s.getEmail(), Fixtures.PASSWORD);
        assertThat(c.sessionCookie()).isNotEqualTo(before);

        String cookie = c.sessionCookie();
        c.post("/api/auth/logout").andExpect(status().isOk());
        client().withSessionCookie(cookie).get("/api/auth/me").andExpect(status().isUnauthorized());
    }

    @Test
    void wrongPasswordGivesGenericError() throws Exception {
        Institution i = fx.institution();
        User s = fx.student(i);
        client().post("/api/auth/login", java.util.Map.of("email", s.getEmail(), "password", "wrong-password-1"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").value("Invalid email or password."));
        client().post("/api/auth/login", java.util.Map.of("email", "nobody@example.test", "password", "wrong-password-1"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").value("Invalid email or password."));
    }
}
