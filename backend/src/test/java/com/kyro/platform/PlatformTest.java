package com.kyro.platform;

import com.kyro.admin.Institution;
import com.kyro.support.ApiClient;
import com.kyro.support.IntegrationTest;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class PlatformTest extends IntegrationTest {

    @Test
    void healthEndpointsArePublic() throws Exception {
        client().get("/healthz").andExpect(status().isOk()).andExpect(jsonPath("$.status").value("ok"));
        client().get("/actuator/health").andExpect(status().isOk()).andExpect(jsonPath("$.status").value("UP"));
    }

    @Test
    void actuatorExposesOnlyHealth() throws Exception {
        Institution i = fx.institution();
        ApiClient admin = login(fx.admin(i).getEmail());
        admin.get("/actuator/env").andExpect(status().isNotFound());
        admin.get("/actuator/beans").andExpect(status().isNotFound());
    }

    @Test
    void anonymousApiCallsGetJson401() throws Exception {
        client().get("/api/teacher/exams")
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith("application/json"))
                .andExpect(jsonPath("$.error").value("unauthorized"))
                .andExpect(jsonPath("$.message").isString());
    }

    @Test
    void legacyServerRenderedPagesAreGone() throws Exception {
        Institution i = fx.institution();
        ApiClient t = login(fx.teacher(i).getEmail());
        t.get("/teacher/dashboard").andExpect(status().isNotFound()).andExpect(jsonPath("$.error").value("not_found"));
        t.get("/static/css/kyro.css").andExpect(status().isNotFound());
    }

    @Test
    void mutatingRequestWithoutCsrfIsRejected() throws Exception {
        Institution i = fx.institution();
        ApiClient t = login(fx.teacher(i).getEmail());
        t.postWithoutCsrf("/api/teacher/classrooms", Map.of("name", "X"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("CSRF token invalid"));
    }

    @Test
    void validationErrorsHaveFieldErrors() throws Exception {
        Institution i = fx.institution();
        ApiClient t = login(fx.teacher(i).getEmail());
        t.post("/api/teacher/classrooms", Map.of("name", ""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("bad_request"))
                .andExpect(jsonPath("$.fieldErrors.name").isString());
    }

    @Test
    void securityHeadersAndRequestIdArePresent() throws Exception {
        client().get("/healthz")
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("X-Frame-Options", "DENY"))
                .andExpect(header().exists("X-Request-Id"));
    }

    @Test
    void pageSizeIsCappedAndSortIsWhitelisted() throws Exception {
        Institution i = fx.institution();
        ApiClient t = login(fx.teacher(i).getEmail());
        t.get("/api/teacher/exams?size=10000").andExpect(status().isOk()).andExpect(jsonPath("$.size").value(100));
        t.get("/api/teacher/exams?sort=passwordHash").andExpect(status().isBadRequest());
    }
}
