package com.forum;

import com.forum.support.IntegrationTestBase;
import com.forum.topic.Topic;
import com.forum.topic.TopicRepository;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Register → login → create thread → list (twice: miss then Redis hit) → read → comment, against real MySQL and
 * Redis. Guards what unit tests with mocks cannot: lazy loading with open-in-view off, entity/schema agreement,
 * and the Redis JSON round trip.
 */
class ForumFlowTest extends IntegrationTestBase {

    @Autowired TopicRepository topicRepository;

    private static final String REGISTER = """
        {"username":"alice","email":"alice@example.com","fullname":"Alice Doe",
         "password":"Passw0rdLong","confirmPassword":"Passw0rdLong"}""";
    private static final String LOGIN = """
        {"username":"alice","password":"Passw0rdLong"}""";

    @Test
    void memberCanPostAndReadBack() throws Exception {
        Topic topic = new Topic();
        topic.setName("Integration topic");
        topic.setThreadCount(0);
        topic.setCommentCount(0);
        Long topicId = topicRepository.save(topic).getId();

        mockMvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content(REGISTER))
            .andExpect(status().isOk());
        MvcResult login = mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(LOGIN))
            .andExpect(status().isOk())
            .andReturn();
        String bearer = "Bearer " + JsonPath.read(login.getResponse().getContentAsString(), "$.data.token");

        MvcResult created = mockMvc.perform(post("/api/threads")
                .header("Authorization", bearer)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"title":"First thread","body":"<p>Hello integration world</p>","topicId":%d}""".formatted(topicId)))
            .andExpect(status().isCreated())
            .andReturn();
        Integer threadId = JsonPath.read(created.getResponse().getContentAsString(), "$.data.id");

        for (int attempt = 0; attempt < 2; attempt++) { // 1st fills the Redis cache, 2nd is served from it
            mockMvc.perform(get("/api/threads").header("Authorization", bearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content[0].title").value("First thread"));
        }

        mockMvc.perform(get("/api/threads/" + threadId).header("Authorization", bearer))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.title").value("First thread"));

        mockMvc.perform(post("/api/threads/" + threadId + "/comments")
                .header("Authorization", bearer)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"body\":\"<p>Nice post</p>\"}"))
            .andExpect(status().isCreated());
        mockMvc.perform(get("/api/threads/" + threadId + "/comments").header("Authorization", bearer))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.content[0].body").value("<p>Nice post</p>"));
    }
}
