package com.kyro.support;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.stereotype.Component;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import java.util.Map;

/**
 * Logs a test user in through the real /api/auth endpoints (CSRF round-trip included) so
 * controller tests exercise the same session + CSRF machinery the SPA relies on.
 */
@Component
public class ApiTestSupport {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;

    public static class AuthedSession {
        public final MockHttpSession session;
        public String csrfToken;

        AuthedSession(MockHttpSession session, String csrfToken) {
            this.session = session;
            this.csrfToken = csrfToken;
        }
    }

    public AuthedSession login(String email, String password) throws Exception {
        MockHttpSession session = new MockHttpSession();
        String csrf = fetchCsrf(session);
        mockMvc.perform(MockMvcRequestBuilders.post("/api/auth/login")
                        .session(session)
                        .header("X-CSRFToken", csrf)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("email", email, "password", password))))
                .andReturn();
        // the session id is rotated on login; refresh the CSRF token bound to the new session.
        String refreshedCsrf = fetchCsrf(session);
        return new AuthedSession(session, refreshedCsrf);
    }

    public String fetchCsrf(MockHttpSession session) throws Exception {
        String body = mockMvc.perform(MockMvcRequestBuilders.get("/api/auth/csrf").session(session))
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(body).get("token").asText();
    }

    public ResultActions get(String path, AuthedSession s) throws Exception {
        return mockMvc.perform(MockMvcRequestBuilders.get(path).session(s.session));
    }

    public ResultActions postJson(String path, Object body, AuthedSession s) throws Exception {
        MockHttpServletRequestBuilder b = MockMvcRequestBuilders.post(path)
                .session(s.session)
                .header("X-CSRFToken", s.csrfToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(body == null ? Map.of() : body));
        return mockMvc.perform(b);
    }

    public ResultActions post(String path, AuthedSession s) throws Exception {
        return mockMvc.perform(MockMvcRequestBuilders.post(path).session(s.session).header("X-CSRFToken", s.csrfToken));
    }
}
