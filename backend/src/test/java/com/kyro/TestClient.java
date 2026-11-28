package com.kyro;

import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class TestClient {

    private final MockMvc mockMvc;
    private MockHttpSession session;
    private String lastHtml = "";

    public TestClient(MockMvc mockMvc) {
        this.mockMvc = mockMvc;
        this.session = new MockHttpSession();
    }

    public void resetSession() {
        this.session = new MockHttpSession();
    }

    public MockHttpSession getSession() {
        return session;
    }

    public void setSession(MockHttpSession session) {
        this.session = session;
    }

    public String getLastHtml() {
        return lastHtml;
    }

    public ResultActions get(String url) throws Exception {
        ResultActions res = mockMvc.perform(MockMvcRequestBuilders.get(url).session(session));
        lastHtml = res.andReturn().getResponse().getContentAsString();
        return res;
    }

    public ResultActions get(String url, String origin, String referer) throws Exception {
        MockHttpServletRequestBuilder builder = MockMvcRequestBuilders.get(url).session(session);
        if (origin != null) builder.header("Origin", origin);
        if (referer != null) builder.header("Referer", referer);
        ResultActions res = mockMvc.perform(builder);
        lastHtml = res.andReturn().getResponse().getContentAsString();
        return res;
    }

    public ResultActions post(String url, Map<String, String> params) throws Exception {
        MockHttpServletRequestBuilder req = MockMvcRequestBuilders.post(url).session(session);
        if (params != null) {
            params.forEach(req::param);
        }
        ResultActions res = mockMvc.perform(req);
        lastHtml = res.andReturn().getResponse().getContentAsString();
        return res;
    }

    public ResultActions post(String url, Map<String, String> params, String origin, String referer) throws Exception {
        MockHttpServletRequestBuilder req = MockMvcRequestBuilders.post(url).session(session);
        if (params != null) {
            params.forEach(req::param);
        }
        if (origin != null) req.header("Origin", origin);
        if (referer != null) req.header("Referer", referer);
        ResultActions res = mockMvc.perform(req);
        lastHtml = res.andReturn().getResponse().getContentAsString();
        return res;
    }

    public ResultActions postJson(String url, String json, String csrfToken) throws Exception {
        MockHttpServletRequestBuilder req = MockMvcRequestBuilders.post(url)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json)
                .session(session);
        if (csrfToken != null) {
            req.header("X-CSRFToken", csrfToken);
        }
        ResultActions res = mockMvc.perform(req);
        lastHtml = res.andReturn().getResponse().getContentAsString();
        return res;
    }

    public ResultActions multipart(String url, MockMultipartFile file, String csrfToken) throws Exception {
        MockHttpServletRequestBuilder req = MockMvcRequestBuilders.multipart(url)
                .file(file)
                .param("csrf_token", csrfToken)
                .session(session);
        ResultActions res = mockMvc.perform(req);
        lastHtml = res.andReturn().getResponse().getContentAsString();
        return res;
    }

    public String getCsrfToken(String path) throws Exception {
        String html = get(path).andReturn().getResponse().getContentAsString();
        Pattern pattern = Pattern.compile("name=\"csrf_token\"[^>]*value=\"([^\"]+)\"");
        Matcher matcher = pattern.matcher(html);
        if (matcher.find()) {
            return matcher.group(1);
        }
        Pattern metaPattern = Pattern.compile("<meta\\s+name=[\"']csrf-token[\"']\\s+content=[\"']([^\"']+)[\"']");
        Matcher metaMatcher = metaPattern.matcher(html);
        if (metaMatcher.find()) {
            return metaMatcher.group(1);
        }
        throw new IllegalStateException("Could not find a CSRF token on " + path);
    }

    public ResultActions registerUser(String email, String password, String name, String role) throws Exception {
        String token = getCsrfToken("/auth/register");
        return post("/auth/register", Map.of(
                "csrf_token", token,
                "name", name,
                "email", email,
                "password", password,
                "confirm_password", password,
                "role", role
        ));
    }

    public ResultActions loginUser(String email, String password) throws Exception {
        String token = getCsrfToken("/auth/login");
        return post("/auth/login", Map.of(
                "csrf_token", token,
                "email", email,
                "password", password
        ));
    }
}
