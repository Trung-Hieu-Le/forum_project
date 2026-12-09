package com.forum;

import com.forum.support.IntegrationTestBase;
import com.forum.user.User;
import com.forum.user.UserRepository;
import com.forum.user.UserRole;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Admin edit and delete of users: who may do it, what is kept, and that a deleted account is gone for good. */
class AdminUserEditDeleteTest extends IntegrationTestBase {

    private static final String PASSWORD = "Edit-delete-pass-42";

    @Autowired UserRepository userRepository;

    private Long register(String username, UserRole role) throws Exception {
        mockMvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content("""
            {"username":"%1$s","email":"%1$s@example.com","fullname":"Edit Delete",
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

    @Test
    void adminEditsAUserAndUniquenessIsEnforced() throws Exception {
        register("ed_admin", UserRole.ADMIN);
        Long targetId = register("ed_target", UserRole.USER);
        register("ed_other", UserRole.USER);
        String admin = login("ed_admin");
        String uri = "/api/admin/users/" + targetId;

        mockMvc.perform(put(uri).header("Authorization", admin).contentType(MediaType.APPLICATION_JSON).content("""
            {"username":"ed_renamed","email":"renamed@example.com","fullname":"Renamed User","phone":"+84123456789"}"""))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.username").value("ed_renamed"))
            .andExpect(jsonPath("$.data.fullname").value("Renamed User"));

        mockMvc.perform(put(uri).header("Authorization", admin).contentType(MediaType.APPLICATION_JSON).content("""
            {"username":"ed_other","email":"renamed@example.com","fullname":"Renamed User"}"""))
            .andExpect(status().isConflict());
        mockMvc.perform(put(uri).header("Authorization", admin).contentType(MediaType.APPLICATION_JSON).content("""
            {"username":"x","email":"not-an-email","fullname":"R"}"""))
            .andExpect(status().isBadRequest());
    }

    @Test
    void onlyAdminMayEditOrDelete() throws Exception {
        register("gate_mod", UserRole.MODERATOR);
        Long targetId = register("gate_target", UserRole.USER);
        String moderator = login("gate_mod");

        mockMvc.perform(put("/api/admin/users/" + targetId).header("Authorization", moderator)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\":\"abc\",\"email\":\"a@example.com\",\"fullname\":\"Abc\"}"))
            .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/admin/users/" + targetId).header("Authorization", moderator))
            .andExpect(status().isForbidden());
    }

    @Test
    void deletedUserIsAnonymisedCannotSignInAndDisappearsFromTheList() throws Exception {
        register("del_admin", UserRole.ADMIN);
        Long targetId = register("del_target", UserRole.USER);
        String admin = login("del_admin");
        String targetToken = login("del_target");

        mockMvc.perform(delete("/api/admin/users/" + targetId).header("Authorization", admin))
            .andExpect(status().isOk());

        User tombstone = userRepository.findById(targetId).orElseThrow();
        assertThat(tombstone.getUsername()).isEqualTo("deleted-" + targetId);
        assertThat(tombstone.getEmail()).endsWith("@deleted.invalid");
        assertThat(tombstone.getDeletedAt()).isNotNull();
        assertThat(tombstone.getEnabled()).isFalse();

        mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\":\"del_target\",\"password\":\"%s\"}".formatted(PASSWORD)))
            .andExpect(status().is4xxClientError());
        mockMvc.perform(get("/api/auth/me").header("Authorization", targetToken)).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/admin/users/" + targetId).header("Authorization", admin)).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/admin/users").param("keyword", "del_target").header("Authorization", admin))
            .andExpect(jsonPath("$.data.content.length()").value(0));
    }

    @Test
    void adminCannotDeleteSelf() throws Exception {
        Long adminId = register("self_admin", UserRole.ADMIN);
        String admin = login("self_admin");

        mockMvc.perform(delete("/api/admin/users/" + adminId).header("Authorization", admin))
            .andExpect(status().isForbidden());
    }
}
