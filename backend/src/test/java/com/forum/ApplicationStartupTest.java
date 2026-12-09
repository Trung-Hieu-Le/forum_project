package com.forum;

import com.forum.support.IntegrationTestBase;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.assertj.core.api.Assertions.assertThat;

/** Boots the whole application: Flyway applies the baseline and Hibernate validates every entity against it. */
class ApplicationStartupTest extends IntegrationTestBase {

    @Autowired JdbcTemplate jdbc;

    @Test
    void flywayAppliedBaselineMigration() {
        Integer applied = jdbc.queryForObject(
            "select count(*) from flyway_schema_history where success = 1 and version = '1'", Integer.class);
        assertThat(applied).isEqualTo(1);
    }

    @Test
    void healthEndpointIsPublic() throws Exception {
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/actuator/health"))
            .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk());
    }
}
