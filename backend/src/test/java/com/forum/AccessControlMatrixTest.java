package com.forum;

import com.forum.support.IntegrationTestBase;
import com.forum.user.User;
import com.forum.user.UserRepository;
import com.forum.user.UserRole;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** 401 (no/invalid credentials) vs 403 (authenticated, wrong role) for each endpoint group. */
class AccessControlMatrixTest extends IntegrationTestBase {

    private static final String PASSWORD = "Matrix-pass-42";

    @Autowired UserRepository userRepository;

    private String tokenFor(String username, UserRole role) throws Exception {
        mockMvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content("""
            {"username":"%1$s","email":"%1$s@example.com","fullname":"Matrix User",
             "password":"%2$s","confirmPassword":"%2$s"}""".formatted(username, PASSWORD)))
            .andExpect(status().isOk());
        User user = userRepository.findByUsername(username).orElseThrow();
        user.setRole(role);
        userRepository.save(user);
        String body = mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\":\"%s\",\"password\":\"%s\"}".formatted(username, PASSWORD)))
            .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return "Bearer " + JsonPath.read(body, "$.data.token");
    }

    @Test
    void anonymousIsUnauthorizedEverywhereProtected() throws Exception {
        for (String path : new String[] {"/api/threads", "/api/notifications", "/api/auth/me",
            "/api/admin/moderation/threads", "/api/admin/users", "/api/settings"}) {
            mockMvc.perform(get(path)).andExpect(status().isUnauthorized())
                .andExpect(header().string("WWW-Authenticate", "Bearer"));
        }
    }

    @Test
    void garbageBearerTokenIsUnauthorized() throws Exception {
        mockMvc.perform(get("/api/threads").header("Authorization", "Bearer not.a.jwt"))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void rolesGateTheAdminAreas() throws Exception {
        String user = tokenFor("mx_user", UserRole.USER);
        String moderator = tokenFor("mx_mod", UserRole.MODERATOR);
        String admin = tokenFor("mx_admin", UserRole.ADMIN);

        // USER: nothing under /api/admin
        mockMvc.perform(get("/api/admin/moderation/threads").header("Authorization", user)).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/admin/users").header("Authorization", user)).andExpect(status().isForbidden());
        // MODERATOR: staff areas yes, user management no
        mockMvc.perform(get("/api/admin/moderation/threads").header("Authorization", moderator)).andExpect(status().isOk());
        mockMvc.perform(get("/api/admin/users").header("Authorization", moderator)).andExpect(status().isForbidden());
        // ADMIN: everything
        mockMvc.perform(get("/api/admin/moderation/threads").header("Authorization", admin)).andExpect(status().isOk());
        mockMvc.perform(get("/api/admin/users").header("Authorization", admin)).andExpect(status().isOk());
        // Reindex is an admin-only operation
        mockMvc.perform(post("/api/admin/search/reindex").header("Authorization", moderator)).andExpect(status().isForbidden());
        mockMvc.perform(post("/api/admin/search/reindex").header("Authorization", admin)).andExpect(status().isAccepted());
        // Any signed-in user can read the forum
        mockMvc.perform(get("/api/threads").header("Authorization", user)).andExpect(status().isOk());
    }
}
