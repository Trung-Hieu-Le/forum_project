package com.forum;

import com.forum.support.IntegrationTestBase;
import com.forum.topic.Topic;
import com.forum.topic.TopicRepository;
import com.forum.user.User;
import com.forum.user.UserRepository;
import com.forum.user.UserRole;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Public profile: login required, no private data, a banner instead of content for disabled/deleted users. */
class ProfileFlowTest extends IntegrationTestBase {

    private static final String PASSWORD = "Profile-flow-pass-42";

    @Autowired UserRepository userRepository;
    @Autowired TopicRepository topicRepository;

    @Autowired PasswordEncoder passwordEncoder;

    /** Created directly: the register endpoint is rate limited and is not what this test is about. */
    private Long register(String username, UserRole role) {
        User user = new User(username, username + "@example.com", passwordEncoder.encode(PASSWORD), role);
        user.setFullname("Profile User");
        return userRepository.save(user).getId();
    }

    private String login(String username) throws Exception {
        String body = mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\":\"%s\",\"password\":\"%s\"}".formatted(username, PASSWORD)))
            .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return "Bearer " + JsonPath.read(body, "$.data.token");
    }

    @Test
    void profileShowsCountsButNeverEmailAndNeedsLogin() throws Exception {
        Long authorId = register("pf_author", UserRole.USER);
        register("pf_viewer", UserRole.USER);
        String author = login("pf_author");
        String viewer = login("pf_viewer");
        Topic topic = new Topic();
        topic.setName("Profile topic");
        topic.setThreadCount(0);
        topic.setCommentCount(0);
        Long topicId = topicRepository.save(topic).getId();
        String body = mockMvc.perform(post("/api/threads").header("Authorization", author)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"title\":\"Profile thread\",\"body\":\"<p>Profile thread body text</p>\",\"topicId\":%d}".formatted(topicId)))
            .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        Integer threadId = JsonPath.read(body, "$.data.id");
        mockMvc.perform(post("/api/threads/" + threadId + "/comments").header("Authorization", author)
                .contentType(MediaType.APPLICATION_JSON).content("{\"body\":\"<p>mine</p>\"}"))
            .andExpect(status().isCreated());

        mockMvc.perform(get("/api/users/" + authorId)).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/users/" + authorId).header("Authorization", viewer))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.username").value("pf_author"))
            .andExpect(jsonPath("$.data.status").value("ACTIVE"))
            .andExpect(jsonPath("$.data.threadCount").value(1))
            .andExpect(jsonPath("$.data.commentCount").value(1))
            .andExpect(jsonPath("$.data.joinedAt").exists())
            .andExpect(jsonPath("$.data.email").doesNotExist())
            .andExpect(jsonPath("$.data.phone").doesNotExist());
        mockMvc.perform(get("/api/users/" + authorId + "/comments").header("Authorization", viewer))
            .andExpect(jsonPath("$.data.content[0].threadTitle").value("Profile thread"));
        mockMvc.perform(get("/api/threads/user/" + authorId).header("Authorization", viewer))
            .andExpect(jsonPath("$.data.content.length()").value(1));
    }

    @Test
    void disabledAndDeletedProfilesShowOnlyABannerExceptToStaff() throws Exception {
        register("pb_admin", UserRole.ADMIN);
        Long disabledId = register("pb_disabled", UserRole.USER);
        Long deletedId = register("pb_deleted", UserRole.USER);
        register("pb_viewer", UserRole.USER);
        String admin = login("pb_admin");
        String viewer = login("pb_viewer");
        String disabled = login("pb_disabled");

        mockMvc.perform(patch("/api/admin/users/" + disabledId + "/enabled").header("Authorization", admin)
                .contentType(MediaType.APPLICATION_JSON).content("{\"enabled\":false}"))
            .andExpect(status().isOk());
        mockMvc.perform(delete("/api/admin/users/" + deletedId).header("Authorization", admin))
            .andExpect(status().isOk());

        mockMvc.perform(get("/api/users/" + disabledId).header("Authorization", viewer))
            .andExpect(jsonPath("$.data.status").value("DISABLED"))
            .andExpect(jsonPath("$.data.threadCount").doesNotExist())
            .andExpect(jsonPath("$.data.joinedAt").doesNotExist());
        mockMvc.perform(get("/api/users/" + deletedId).header("Authorization", viewer))
            .andExpect(jsonPath("$.data.status").value("DELETED"));
        // staff still see a disabled profile in full; a user sees their own as a banner too
        mockMvc.perform(get("/api/users/" + disabledId).header("Authorization", admin))
            .andExpect(jsonPath("$.data.status").value("DISABLED"))
            .andExpect(jsonPath("$.data.joinedAt").exists());
        mockMvc.perform(get("/api/users/" + disabledId).header("Authorization", disabled))
            .andExpect(jsonPath("$.data.joinedAt").doesNotExist());
    }
}
