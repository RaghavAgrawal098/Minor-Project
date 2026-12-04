package com.kyro.auth;

import com.fasterxml.jackson.databind.JsonNode;
import com.kyro.admin.Institution;
import com.kyro.support.ApiClient;
import com.kyro.support.Fixtures;
import com.kyro.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class ProfileApiTest extends IntegrationTest {

    @Autowired UserRepository users;

    @Test
    void updateNameAndChangePasswordSignsOutOtherDevices() throws Exception {
        User u = fx.student(fx.institution());
        ApiClient laptop = login(u.getEmail());
        ApiClient phone = login(u.getEmail());
        laptop.put("/api/profile", Map.of("name", "Renamed Person")).andExpect(jsonPath("$.name").value("Renamed Person"));
        laptop.post("/api/profile/password", Map.of("currentPassword", "nope-nope-nope-1", "newPassword", "fresh-passphrase-11"))
                .andExpect(status().isBadRequest());
        laptop.post("/api/profile/password", Map.of("currentPassword", Fixtures.PASSWORD, "newPassword", "fresh-passphrase-11"))
                .andExpect(status().isOk());
        phone.get("/api/auth/me").andExpect(status().isUnauthorized());
        laptop.get("/api/auth/me").andExpect(status().isOk());
    }

    @Test
    void listAndRevokeSessionsNeverExposesRealSessionIds() throws Exception {
        User u = fx.teacher(fx.institution());
        ApiClient a = login(u.getEmail());
        ApiClient b = login(u.getEmail());
        JsonNode list = ApiClient.body(a.get("/api/profile/sessions").andExpect(status().isOk()));
        assertThat(list.size()).isEqualTo(2);
        String other = null;
        for (JsonNode s : list) {
            assertThat(s.get("id").asText()).isNotEqualTo(a.sessionCookie()).isNotEqualTo(b.sessionCookie());
            if (!s.get("current").asBoolean()) other = s.get("id").asText();
        }
        a.delete("/api/profile/sessions/" + other).andExpect(status().isNoContent());
        b.get("/api/auth/me").andExpect(status().isUnauthorized());
        a.delete("/api/profile/sessions/does-not-exist").andExpect(status().isNotFound());
    }

    @Test
    void deleteAccountAnonymisesAndBlocksLogin() throws Exception {
        User u = fx.student(fx.institution());
        ApiClient c = login(u.getEmail());
        c.delete("/api/profile").andExpect(status().isBadRequest()); // password required
        c.send("DELETE", "/api/profile", Map.of("password", Fixtures.PASSWORD)).andExpect(status().isOk());
        User after = users.findById(u.getId()).orElseThrow();
        assertThat(after.getEmail()).endsWith("@deleted.invalid");
        assertThat(after.getName()).isEqualTo("Deleted user");
        assertThat(after.isDeleted()).isTrue();
        client().post("/api/auth/login", Map.of("email", u.getEmail(), "password", Fixtures.PASSWORD)).andExpect(status().isBadRequest());
    }

    @Test
    void lastAdminCannotDeleteThemselves() throws Exception {
        User admin = fx.admin(fx.institution());
        login(admin.getEmail()).send("DELETE", "/api/profile", Map.of("password", Fixtures.PASSWORD)).andExpect(status().isConflict());
    }

    @Test
    void twoFactorIsOffByDefault() throws Exception {
        login(fx.teacher(fx.institution()).getEmail()).post("/api/profile/2fa/setup").andExpect(status().isNotFound());
    }

    @Test
    void avatarUploadNeedsStorageAndRealImage() throws Exception {
        ApiClient c = login(fx.student(fx.institution()).getEmail());
        c.upload("/api/profile/avatar", "a.png", "image/png", "not an image".getBytes()).andExpect(status().isBadRequest());
        byte[] png = {(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 0};
        c.upload("/api/profile/avatar", "a.png", "image/png", png).andExpect(status().isServiceUnavailable());
    }
}
