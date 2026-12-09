package com.forum.limits;

import com.forum.support.IntegrationTestBase;
import com.forum.topic.Topic;
import com.forum.user.User;
import com.forum.thread.ForumThread;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The entities own the value rules: the database columns and the public limits must report the same numbers. */
class FieldLimitsTest extends IntegrationTestBase {

    @Autowired JdbcTemplate jdbc;

    private int columnLength(String table, String column) {
        return jdbc.queryForObject("""
            select character_maximum_length from information_schema.columns
            where table_schema = database() and table_name = ? and column_name = ?
            """, Integer.class, table, column);
    }

    @Test
    void databaseColumnsMatchTheEntityLimits() {
        assertThat(columnLength("users", "username")).isEqualTo(User.USERNAME_MAX);
        assertThat(columnLength("users", "fullname")).isEqualTo(User.FULLNAME_MAX);
        assertThat(columnLength("users", "avatar")).isEqualTo(User.AVATAR_URL_MAX);
        assertThat(columnLength("threads", "title")).isEqualTo(ForumThread.TITLE_MAX);
        assertThat(columnLength("topics", "name")).isEqualTo(Topic.NAME_MAX);
        assertThat(columnLength("topics", "icon")).isEqualTo(Topic.ICON_MAX);
    }

    @Test
    void limitsEndpointIsPublicAndReportsTheEntityRules() throws Exception {
        mockMvc.perform(get("/api/limits"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.username.min").value(User.USERNAME_MIN))
            .andExpect(jsonPath("$.data.username.max").value(30))
            .andExpect(jsonPath("$.data.password.max").value(User.PASSWORD_MAX))
            .andExpect(jsonPath("$.data.threadTitle.max").value(ForumThread.TITLE_MAX))
            .andExpect(jsonPath("$.data.phonePattern").value(User.PHONE_REGEX));
    }
}
