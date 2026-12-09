package com.forum;

import com.forum.support.IntegrationTestBase;
import com.forum.thread.ForumThread;
import com.forum.thread.ThreadRepository;
import com.forum.thread.ThreadStatus;
import com.forum.thread.Visibility;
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

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Following threads and users over HTTP: idempotent, rule-bound, listed, and reflected on the profile. */
class FollowFlowTest extends IntegrationTestBase {

    private static final String PASSWORD = "Follow-flow-pass-42";

    @Autowired UserRepository userRepository;
    @Autowired TopicRepository topicRepository;
    @Autowired ThreadRepository threadRepository;
    @Autowired PasswordEncoder passwordEncoder;

    private User user(String name, UserRole role) {
        User user = new User(name, name + "@example.com", passwordEncoder.encode(PASSWORD), role);
        user.setFullname("Follow User");
        return userRepository.save(user);
    }

    private String login(String username) throws Exception {
        String body = mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\":\"%s\",\"password\":\"%s\"}".formatted(username, PASSWORD)))
            .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return "Bearer " + JsonPath.read(body, "$.data.token");
    }

    private ForumThread thread(User owner, Visibility visibility) {
        Topic topic = new Topic();
        topic.setName("Follow flow " + owner.getUsername() + visibility);
        topic.setThreadCount(0);
        topic.setCommentCount(0);
        ForumThread t = new ForumThread();
        t.setTitle("Followed thread");
        t.setBody("<p>some body text</p>");
        t.setCreatedBy(owner);
        t.setTopic(topicRepository.save(topic));
        t.setVisibility(visibility);
        t.setStatus(ThreadStatus.ACTIVE);
        t.setCommentCount(0L);
        t.setViewCount(0L);
        return threadRepository.save(t);
    }

    @Test
    void followingAThreadIsIdempotentListedAndRemovable() throws Exception {
        User owner = user("ff_owner", UserRole.USER);
        user("ff_reader", UserRole.USER);
        String reader = login("ff_reader");
        ForumThread thread = thread(owner, Visibility.PUBLIC);
        String uri = "/api/threads/" + thread.getId() + "/follow";

        mockMvc.perform(get(uri).header("Authorization", reader)).andExpect(jsonPath("$.data.followed").value(false));
        mockMvc.perform(put(uri).header("Authorization", reader)).andExpect(status().isOk());
        mockMvc.perform(put(uri).header("Authorization", reader)).andExpect(status().isOk());
        mockMvc.perform(get(uri).header("Authorization", reader)).andExpect(jsonPath("$.data.followed").value(true));
        mockMvc.perform(get("/api/me/follows/threads").header("Authorization", reader))
            .andExpect(jsonPath("$.data.content.length()").value(1))
            .andExpect(jsonPath("$.data.content[0].id").value(thread.getId().intValue()));

        mockMvc.perform(delete(uri).header("Authorization", reader)).andExpect(status().isOk());
        mockMvc.perform(get("/api/me/follows/threads").header("Authorization", reader))
            .andExpect(jsonPath("$.data.content.length()").value(0));
    }

    @Test
    void aPrivateThreadOfSomeoneElseCannotBeFollowed() throws Exception {
        User owner = user("fx_owner", UserRole.USER);
        user("fx_other", UserRole.USER);
        String other = login("fx_other");
        ForumThread thread = thread(owner, Visibility.PRIVATE);

        mockMvc.perform(put("/api/threads/" + thread.getId() + "/follow").header("Authorization", other))
            .andExpect(status().isForbidden());
    }

    @Test
    void followingUsersEnforcesTheRulesAndShowsOnTheProfile() throws Exception {
        User target = user("fu_target", UserRole.USER);
        User disabled = user("fu_disabled", UserRole.USER);
        disabled.setEnabled(false);
        userRepository.save(disabled);
        User me = user("fu_me", UserRole.USER);
        String token = login("fu_me");

        mockMvc.perform(put("/api/users/" + me.getId() + "/follow").header("Authorization", token))
            .andExpect(status().isBadRequest());
        mockMvc.perform(put("/api/users/" + disabled.getId() + "/follow").header("Authorization", token))
            .andExpect(status().isBadRequest());
        mockMvc.perform(put("/api/users/" + target.getId() + "/follow").header("Authorization", token))
            .andExpect(status().isOk());
        mockMvc.perform(put("/api/users/" + target.getId() + "/follow").header("Authorization", token))
            .andExpect(status().isOk());

        mockMvc.perform(get("/api/users/" + target.getId()).header("Authorization", token))
            .andExpect(jsonPath("$.data.followerCount").value(1))
            .andExpect(jsonPath("$.data.followedByMe").value(true));
        mockMvc.perform(get("/api/users/" + me.getId()).header("Authorization", token))
            .andExpect(jsonPath("$.data.followingCount").value(1));
        mockMvc.perform(get("/api/me/follows/users").header("Authorization", token))
            .andExpect(jsonPath("$.data.content[0].username").value("fu_target"));

        mockMvc.perform(delete("/api/users/" + target.getId() + "/follow").header("Authorization", token))
            .andExpect(status().isOk());
        mockMvc.perform(get("/api/users/" + target.getId()).header("Authorization", token))
            .andExpect(jsonPath("$.data.followedByMe").value(false));
    }

    @Test
    void aDisabledAccountCannotFollow() throws Exception {
        User target = user("fz_target", UserRole.USER);
        user("fz_me", UserRole.USER);
        login("fz_me");
        User me = userRepository.findByUsername("fz_me").orElseThrow();
        me.setEnabled(false);
        userRepository.save(me);
        String disabledToken = login("fz_me");

        mockMvc.perform(put("/api/users/" + target.getId() + "/follow").header("Authorization", disabledToken))
            .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/me/follows/users").header("Authorization", disabledToken))
            .andExpect(status().isOk());
    }
}
