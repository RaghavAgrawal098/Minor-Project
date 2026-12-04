package com.kyro.support;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.Cookie;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Browser-like test client: keeps cookies (the JDBC session cookie) between requests and sends the CSRF header,
 * exactly like the SPA. This exercises spring-session-jdbc for real (MockHttpSession would bypass it).
 */
public class ApiClient {

    private static final ObjectMapper JSON = new ObjectMapper().findAndRegisterModules();

    private final MockMvc mvc;
    private final Map<String, Cookie> cookies = new LinkedHashMap<>();
    private String csrf;

    public ApiClient(MockMvc mvc) {
        this.mvc = mvc;
    }

    public static String json(Object o) {
        try {
            return JSON.writeValueAsString(o);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    public static JsonNode body(ResultActions r) throws Exception {
        String s = r.andReturn().getResponse().getContentAsString();
        return s.isEmpty() ? JSON.nullNode() : JSON.readTree(s);
    }

    public String sessionCookie() {
        Cookie c = cookies.get("KYRO_SESSION");
        return c == null ? null : c.getValue();
    }

    public ApiClient withSessionCookie(String value) {
        cookies.put("KYRO_SESSION", new Cookie("KYRO_SESSION", value));
        csrf = null;
        return this;
    }

    public String refreshCsrf() throws Exception {
        ResultActions r = perform(MockMvcRequestBuilders.get("/api/auth/csrf"), false);
        csrf = body(r).get("token").asText();
        return csrf;
    }

    public ResultActions login(String email, String password) throws Exception {
        ResultActions r = post("/api/auth/login", Map.of("email", email, "password", password));
        r.andExpect(status().isOk());
        csrf = null; // session id rotated -> CSRF token lives in the new session (copied), refresh lazily anyway
        return r;
    }

    public ResultActions get(String path) throws Exception {
        return perform(MockMvcRequestBuilders.get(path), false);
    }

    public ResultActions post(String path, Object body) throws Exception {
        return send(HttpMethod.POST, path, body);
    }

    public ResultActions post(String path) throws Exception {
        return send(HttpMethod.POST, path, null);
    }

    public ResultActions put(String path, Object body) throws Exception {
        return send(HttpMethod.PUT, path, body);
    }

    public ResultActions patch(String path, Object body) throws Exception {
        return send(HttpMethod.PATCH, path, body);
    }

    public ResultActions send(String method, String path, Object body) throws Exception {
        return send(HttpMethod.valueOf(method), path, body);
    }

    public ResultActions delete(String path) throws Exception {
        return send(HttpMethod.DELETE, path, null);
    }

    /** Sends a mutating request WITHOUT the CSRF header (for CSRF tests). */
    public ResultActions postWithoutCsrf(String path, Object body) throws Exception {
        MockHttpServletRequestBuilder b = MockMvcRequestBuilders.post(path).contentType(MediaType.APPLICATION_JSON).content(json(body));
        return perform(b, false);
    }

    public ResultActions upload(String path, String fileName, String contentType, byte[] content) throws Exception {
        MockMultipartHttpServletRequestBuilder b = MockMvcRequestBuilders.multipart(path)
                .file(new MockMultipartFile("file", fileName, contentType, content));
        return perform(b, true);
    }

    private ResultActions send(HttpMethod method, String path, Object body) throws Exception {
        MockHttpServletRequestBuilder b = MockMvcRequestBuilders.request(method, path);
        if (body != null) b.contentType(MediaType.APPLICATION_JSON).content(json(body));
        return perform(b, true);
    }

    private ResultActions perform(MockHttpServletRequestBuilder b, boolean mutating) throws Exception {
        if (mutating) {
            if (csrf == null) refreshCsrf();
            b.header("X-CSRFToken", csrf);
        }
        b.header("User-Agent", "kyro-test");
        if (!cookies.isEmpty()) b.cookie(cookies.values().toArray(new Cookie[0]));
        ResultActions r = mvc.perform(b);
        capture(r.andReturn());
        return r;
    }

    private void capture(MvcResult result) {
        MockHttpServletResponse res = result.getResponse();
        for (Cookie c : res.getCookies()) {
            if (c.getMaxAge() == 0 || c.getValue() == null || c.getValue().isEmpty()) cookies.remove(c.getName());
            else cookies.put(c.getName(), c);
        }
    }
}
