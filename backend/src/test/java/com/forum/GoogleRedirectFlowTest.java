package com.forum;

import com.forum.support.IntegrationTestBase;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MvcResult;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** With credentials configured, /oauth2/authorization/google must start an authorization-code + PKCE flow. */
@TestPropertySource(properties = {
    "app.google.client-id=test-client.apps.googleusercontent.com",
    "app.google.client-secret=test-secret"
})
class GoogleRedirectFlowTest extends IntegrationTestBase {

    @Test
    void redirectsToGoogleWithStateNonceAndPkce() throws Exception {
        MvcResult result = mockMvc.perform(get("/oauth2/authorization/google"))
            .andExpect(status().isFound()).andReturn();

        String location = result.getResponse().getRedirectedUrl();
        assertThat(location).startsWith("https://accounts.google.com/o/oauth2/v2/auth")
            .contains("response_type=code")
            .contains("client_id=test-client.apps.googleusercontent.com")
            .contains("scope=openid%20email%20profile")
            .contains("state=")
            .contains("nonce=")
            .contains("code_challenge=")
            .contains("code_challenge_method=S256")
            .contains("redirect_uri=http://localhost:8888/login/oauth2/code/google");
    }

    @Test
    void callbackWithoutValidStateFallsBackToLoginPage() throws Exception {
        MvcResult result = mockMvc.perform(get("/login/oauth2/code/google").param("code", "x").param("state", "forged"))
            .andExpect(status().isFound()).andReturn();

        assertThat(result.getResponse().getRedirectedUrl()).contains("/login?error=");
        assertThat(result.getResponse().getHeader("Set-Cookie")).isNull();
    }
}
