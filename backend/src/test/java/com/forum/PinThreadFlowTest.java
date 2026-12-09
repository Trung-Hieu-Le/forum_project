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

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Pinning: staff only, one per topic, only a listed public thread, and it leads the topic page. */
class PinThreadFlowTest extends IntegrationTestBase {

    private static final String PASSWORD = "Pin-flow-pass-42";

    @Autowired UserRepository userRepository;
    @Autowired TopicRepository topicRepository;
    @Autowired ThreadRepository threadRepository;
    @Autowired PasswordEncoder passwordEncoder;

    private User user(String name, UserRole role) {
        User user = new User(name, name + "@example.com", passwordEncoder.encode(PASSWORD), role);
        user.setFullname("Pin User");
        return userRepository.save(user);
    }

    private String login(String username) throws Exception {
        String body = mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\":\"%s\",\"password\":\"%s\"}".formatted(username, PASSWORD)))
            .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return "Bearer " + JsonPath.read(body, "$.data.token");
    }

    private Topic topic(String name) {
        Topic topic = new Topic();
        topic.setName(name);
        topic.setThreadCount(0);
        topic.setCommentCount(0);
        return topicRepository.save(topic);
    }

    private ForumThread thread(User owner, Topic topic, String title) {
        ForumThread t = new ForumThread();
        t.setTitle(title);
        t.setBody("<p>pinned body text</p>");
        t.setCreatedBy(owner);
        t.setTopic(topic);
        t.setVisibility(Visibility.PUBLIC);
        t.setStatus(ThreadStatus.ACTIVE);
        t.setCommentCount(0L);
        t.setViewCount(0L);
        return threadRepository.save(t);
    }

    private String pin(String token, Long id, boolean pinned) {
        return "{\"pinned\":" + pinned + "}";
    }

    @Test
    void pinningReplacesThePreviousPinAndLeadsTheTopicPage() throws Exception {
        User owner = user("pn_owner", UserRole.USER);
        user("pn_mod", UserRole.MODERATOR);
        String mod = login("pn_mod");
        Topic topic = topic("Pin topic one");
        Topic other = topic("Pin topic two");
        ForumThread first = thread(owner, topic, "First (oldest)");
        ForumThread second = thread(owner, topic, "Second");
        ForumThread newest = thread(owner, topic, "Newest");
        ForumThread elsewhere = thread(owner, other, "Other topic thread");

        mockMvc.perform(patch("/api/admin/moderation/threads/" + first.getId() + "/pin").header("Authorization", mod)
                .contentType(MediaType.APPLICATION_JSON).content(pin(mod, first.getId(), true)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.thread.pinned").value(true))
            .andExpect(jsonPath("$.data.replacedThreadId").doesNotExist());
        mockMvc.perform(patch("/api/admin/moderation/threads/" + elsewhere.getId() + "/pin").header("Authorization", mod)
                .contentType(MediaType.APPLICATION_JSON).content(pin(mod, elsewhere.getId(), true)))
            .andExpect(status().isOk());
        mockMvc.perform(patch("/api/admin/moderation/threads/" + second.getId() + "/pin").header("Authorization", mod)
                .contentType(MediaType.APPLICATION_JSON).content(pin(mod, second.getId(), true)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.replacedThreadId").value(first.getId().intValue()));

        assertThat(threadRepository.findById(first.getId()).orElseThrow().getPinned()).isFalse();
        assertThat(threadRepository.findById(second.getId()).orElseThrow().getPinned()).isTrue();
        assertThat(threadRepository.findById(elsewhere.getId()).orElseThrow().getPinned()).isTrue(); // other topic untouched

        mockMvc.perform(get("/api/topics/" + topic.getId() + "/threads").header("Authorization", mod))
            .andExpect(jsonPath("$.data.content[0].title").value("Second"))
            .andExpect(jsonPath("$.data.content[0].pinned").value(true));
        // the global feed puts pinned threads first whatever the sort (other tests may have pinned more)
        for (String uri : new String[]{"/api/threads", "/api/threads?sortBy=createdAt&sortDir=ASC"}) {
            String feed = mockMvc.perform(get(uri + (uri.contains("?") ? "&" : "?") + "size=50").header("Authorization", mod))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
            java.util.List<Boolean> pinnedFlags = JsonPath.read(feed, "$.data.content[*].pinned");
            assertThat(pinnedFlags).contains(true, false).isSortedAccordingTo(java.util.Comparator.reverseOrder());
        }
        assertThat(newest.getId()).isNotNull();
    }

    @Test
    void onlyStaffMayPinAndOnlyAPublicListedThread() throws Exception {
        User owner = user("pg_owner", UserRole.USER);
        user("pg_user", UserRole.USER);
        user("pg_admin", UserRole.ADMIN);
        String plain = login("pg_user");
        String admin = login("pg_admin");
        Topic topic = topic("Pin topic gate");
        ForumThread thread = thread(owner, topic, "Gate thread");
        ForumThread locked = thread(owner, topic, "Archived thread");
        locked.setStatus(ThreadStatus.ARCHIVED);
        threadRepository.save(locked);
        String uri = "/api/admin/moderation/threads/" + thread.getId() + "/pin";

        mockMvc.perform(patch(uri).header("Authorization", plain)
                .contentType(MediaType.APPLICATION_JSON).content("{\"pinned\":true}"))
            .andExpect(status().isForbidden());
        mockMvc.perform(patch("/api/admin/moderation/threads/" + locked.getId() + "/pin").header("Authorization", admin)
                .contentType(MediaType.APPLICATION_JSON).content("{\"pinned\":true}"))
            .andExpect(status().isBadRequest());

        mockMvc.perform(patch(uri).header("Authorization", admin)
                .contentType(MediaType.APPLICATION_JSON).content("{\"pinned\":true}")).andExpect(status().isOk());
        // hiding the pinned thread (as its owner would) drops the pin
        mockMvc.perform(patch("/api/admin/moderation/threads/" + thread.getId() + "/visibility")
                .header("Authorization", admin)).andExpect(status().isOk());
        assertThat(threadRepository.findById(thread.getId()).orElseThrow().getPinned()).isFalse();
    }

    @Test
    void concurrentPinsInOneTopicAllSucceedAndLeaveExactlyOnePin() throws Exception {
        User owner = user("pc_owner", UserRole.USER);
        user("pc_mod", UserRole.MODERATOR);
        String mod = login("pc_mod");
        Topic topic = topic("Pin topic race");
        java.util.List<ForumThread> threads = new java.util.ArrayList<>();
        for (int i = 0; i < 6; i++) threads.add(thread(owner, topic, "Race thread " + i));

        var pool = java.util.concurrent.Executors.newFixedThreadPool(threads.size());
        var start = new java.util.concurrent.CountDownLatch(1);
        try {
            java.util.List<java.util.concurrent.Future<Integer>> results = new java.util.ArrayList<>();
            for (ForumThread t : threads) {
                results.add(pool.submit(() -> {
                    start.await();
                    return mockMvc.perform(patch("/api/admin/moderation/threads/" + t.getId() + "/pin")
                            .header("Authorization", mod).contentType(MediaType.APPLICATION_JSON)
                            .content("{\"pinned\":true}")).andReturn().getResponse().getStatus();
                }));
            }
            start.countDown();
            for (var r : results) assertThat(r.get(30, java.util.concurrent.TimeUnit.SECONDS)).isEqualTo(200);
        } finally {
            pool.shutdownNow();
        }

        assertThat(threads.stream().filter(t -> threadRepository.findById(t.getId()).orElseThrow().getPinned()).count())
            .isEqualTo(1);
    }
}
