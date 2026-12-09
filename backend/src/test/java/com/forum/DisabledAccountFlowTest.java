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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Disabled = read-only but signed in; deleted = gone; the appeal reaches the admin who disabled the account. */
class DisabledAccountFlowTest extends IntegrationTestBase {

    private static final String PASSWORD = "Disabled-flow-pass-42";

    @Autowired UserRepository userRepository;

    private Long register(String username, UserRole role) throws Exception {
        mockMvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content("""
            {"username":"%1$s","email":"%1$s@example.com","fullname":"Flow User",
             "password":"%2$s","confirmPassword":"%2$s"}""".formatted(username, PASSWORD)))
            .andExpect(status().isOk());
        User user = userRepository.findByUsername(username).orElseThrow();
        user.setRole(role);
        return userRepository.save(user).getId();
    }

    private String login(String username) throws Exception {
        String body = mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\":\"%s\",\"password\":\"%s\"}".formatted(username, PASSWORD)))
            .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return "Bearer " + JsonPath.read(body, "$.data.token");
    }

    private void setEnabled(String adminToken, Long id, boolean enabled) throws Exception {
        mockMvc.perform(patch("/api/admin/users/" + id + "/enabled").header("Authorization", adminToken)
                .contentType(MediaType.APPLICATION_JSON).content("{\"enabled\":" + enabled + "}"))
            .andExpect(status().isOk());
    }

    @Test
    void adminDisabledUserSignsInReadsButCannotWriteAndAppealsOncePerDay() throws Exception {
        Long adminId = register("fl_admin", UserRole.ADMIN);
        Long userId = register("fl_user", UserRole.USER);
        String admin = login("fl_admin");
        setEnabled(admin, userId, false);

        String user = login("fl_user"); // disabled accounts still sign in
        mockMvc.perform(get("/api/auth/me").header("Authorization", user))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.user.enabled").value(false))
            .andExpect(jsonPath("$.data.user.selfDisabled").value(false));
        mockMvc.perform(get("/api/topics").header("Authorization", user)).andExpect(status().isOk());

        mockMvc.perform(put("/api/auth/profile").header("Authorization", user)
                .contentType(MediaType.APPLICATION_JSON).content("{\"fullname\":\"New Name\"}"))
            .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/me/enable").header("Authorization", user)).andExpect(status().isForbidden());

        mockMvc.perform(post("/api/me/enable-request").header("Authorization", user)).andExpect(status().isOk());
        mockMvc.perform(post("/api/me/enable-request").header("Authorization", user)).andExpect(status().isTooManyRequests());

        // exactly one notification, to the admin who disabled the account
        mockMvc.perform(get("/api/notifications").header("Authorization", admin))
            .andExpect(jsonPath("$.data.content.length()").value(1))
            .andExpect(jsonPath("$.data.content[0].kind").value("ENABLE_REQUEST"))
            .andExpect(jsonPath("$.data.content[0].actor.username").value("fl_user"));

        setEnabled(admin, userId, true);
        User reloaded = userRepository.findById(userId).orElseThrow();
        org.assertj.core.api.Assertions.assertThat(reloaded.getEnableRequestedAt()).isNull();
        org.assertj.core.api.Assertions.assertThat(adminId).isNotNull();
    }

    @Test
    void selfDisabledUserEnablesThemselfWithoutAdmin() throws Exception {
        register("sd_user", UserRole.USER);
        String user = login("sd_user");

        mockMvc.perform(post("/api/me/disable").header("Authorization", user))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.enabled").value(false))
            .andExpect(jsonPath("$.data.selfDisabled").value(true));
        mockMvc.perform(post("/api/me/enable-request").header("Authorization", user)).andExpect(status().isForbidden());
        mockMvc.perform(post("/api/me/enable").header("Authorization", user))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.enabled").value(true));
        mockMvc.perform(put("/api/auth/profile").header("Authorization", user)
                .contentType(MediaType.APPLICATION_JSON).content("{\"fullname\":\"Back Again\"}"))
            .andExpect(status().isOk());
    }

    @Test
    void adminsCannotBeDisabledDemotedOrDeleted() throws Exception {
        register("ap_admin", UserRole.ADMIN);
        Long otherAdmin = register("ap_admin2", UserRole.ADMIN);
        String admin = login("ap_admin");

        mockMvc.perform(patch("/api/admin/users/" + otherAdmin + "/enabled").header("Authorization", admin)
                .contentType(MediaType.APPLICATION_JSON).content("{\"enabled\":false}"))
            .andExpect(status().isForbidden());
        mockMvc.perform(patch("/api/admin/users/" + otherAdmin + "/role").header("Authorization", admin)
                .contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"USER\"}"))
            .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/admin/users/" + otherAdmin).header("Authorization", admin))
            .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/me/disable").header("Authorization", admin)).andExpect(status().isForbidden());
    }
}
