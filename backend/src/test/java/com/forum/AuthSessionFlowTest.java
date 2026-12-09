package com.forum;

import com.forum.auth.RefreshToken;
import com.forum.auth.RefreshTokenRepository;
import com.forum.support.IntegrationTestBase;
import com.forum.user.User;
import com.forum.user.UserRepository;
import com.jayway.jsonpath.JsonPath;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Login → refresh rotation → reuse detection → logout → global revocation, against the real stack. */
class AuthSessionFlowTest extends IntegrationTestBase {

    private static final String PASSWORD = "Tr0ub4dor-and-3";

    @Autowired UserRepository userRepository;
    @Autowired RefreshTokenRepository refreshTokenRepository;

    private void register(String username) throws Exception {
        mockMvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content("""
            {"username":"%1$s","email":"%1$s@example.com","fullname":"Test User",
             "password":"%2$s","confirmPassword":"%2$s"}""".formatted(username, PASSWORD)))
            .andExpect(status().isOk());
    }

    private MvcResult login(String username) throws Exception {
        return mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\":\"%s\",\"password\":\"%s\"}".formatted(username, PASSWORD)))
            .andExpect(status().isOk()).andReturn();
    }

    private static String refreshCookieValue(MvcResult result) {
        String header = result.getResponse().getHeader(HttpHeaders.SET_COOKIE);
        assertThat(header).contains("forum_refresh=").contains("HttpOnly").contains("SameSite=Strict")
            .contains("Path=/api/auth");
        return header.substring("forum_refresh=".length(), header.indexOf(';'));
    }

    private ResultActions refresh(String cookie) throws Exception {
        return mockMvc.perform(post("/api/auth/refresh").cookie(new Cookie("forum_refresh", cookie)));
    }

    @Test
    void loginIssuesAccessTokenAndHttpOnlyRefreshCookie() throws Exception {
        register("sess1");
        MvcResult login = login("sess1");

        assertThat(refreshCookieValue(login)).isNotBlank();
        String access = JsonPath.read(login.getResponse().getContentAsString(), "$.data.token");
        mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + access))
            .andExpect(status().isOk());
    }

    @Test
    void refreshRotatesTokenAndRetiredTokenRevokesTheFamily() throws Exception {
        register("sess2");
        String first = refreshCookieValue(login("sess2"));

        MvcResult rotated = refresh(first).andExpect(status().isOk())
            .andExpect(jsonPath("$.data.token").isNotEmpty())
            .andExpect(jsonPath("$.data.user.username").value("sess2")).andReturn();
        String second = refreshCookieValue(rotated);
        assertThat(second).isNotEqualTo(first);

        // Replaying the retired token is theft: it fails AND kills the legitimate successor.
        // (Outside the short grace window that lets two tabs refresh at once.)
        ageFamily(second);
        refresh(first).andExpect(status().isUnauthorized());
        refresh(second).andExpect(status().isUnauthorized());
    }

    @Test
    void secondRefreshWithTheSameCookieRightAfterRotationKeepsTheSession() throws Exception {
        register("sess2b");
        String first = refreshCookieValue(login("sess2b"));

        String second = refreshCookieValue(refresh(first).andExpect(status().isOk()).andReturn());
        // The other tab still holds `first`: accepted, and the earlier successor keeps working too.
        refresh(first).andExpect(status().isOk());
        refresh(second).andExpect(status().isOk());
    }

    private static String sha256(String value) {
        try {
            return java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256")
                .digest(value.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Pretends the family's tokens were issued a minute ago, i.e. the grace window has passed. */
    private void ageFamily(String cookie) {
        RefreshToken token = refreshTokenRepository.findAll().stream()
            .filter(t -> t.getTokenHash().equals(sha256(cookie))).findFirst().orElseThrow();
        refreshTokenRepository.findAll().stream()
            .filter(t -> t.getFamilyId().equals(token.getFamilyId()))
            .forEach(t -> {
                t.setCreatedAt(java.time.Instant.now().minusSeconds(60));
                refreshTokenRepository.save(t);
            });
    }

    @Test
    void refreshWithoutCookieOrFromForeignOriginIsRejected() throws Exception {
        mockMvc.perform(post("/api/auth/refresh")).andExpect(status().isUnauthorized());

        register("sess3");
        String cookie = refreshCookieValue(login("sess3"));
        mockMvc.perform(post("/api/auth/refresh").cookie(new Cookie("forum_refresh", cookie))
                .header(HttpHeaders.ORIGIN, "https://evil.example"))
            .andExpect(status().isForbidden());
    }

    @Test
    void logoutRevokesOnlyThatSessionAndClearsCookie() throws Exception {
        register("sess4");
        String tabA = refreshCookieValue(login("sess4"));
        String tabB = refreshCookieValue(login("sess4"));

        MvcResult out = mockMvc.perform(post("/api/auth/logout").cookie(new Cookie("forum_refresh", tabA)))
            .andExpect(status().isOk()).andReturn();
        assertThat(out.getResponse().getHeader(HttpHeaders.SET_COOKIE)).contains("Max-Age=0");

        refresh(tabA).andExpect(status().isUnauthorized());
        refresh(tabB).andExpect(status().isOk());
    }

    @Test
    void passwordChangeEndsEverySession() throws Exception {
        register("sess5");
        MvcResult login = login("sess5");
        String cookie = refreshCookieValue(login);
        String access = JsonPath.read(login.getResponse().getContentAsString(), "$.data.token");

        mockMvc.perform(post("/api/auth/change-password").header("Authorization", "Bearer " + access)
                .contentType(MediaType.APPLICATION_JSON).content("""
                    {"currentPassword":"%s","newPassword":"An0ther-long-one","confirmPassword":"An0ther-long-one"}"""
                    .formatted(PASSWORD)))
            .andExpect(status().isOk());

        refresh(cookie).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + access))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void legacyBcryptHashIsAcceptedAndUpgradedToArgon2id() throws Exception {
        register("sess6");
        User user = userRepository.findByUsername("sess6").orElseThrow();
        user.setPassword(new BCryptPasswordEncoder().encode(PASSWORD));
        userRepository.save(user);

        login("sess6");

        assertThat(userRepository.findByUsername("sess6").orElseThrow().getPassword()).startsWith("{argon2}");
    }

    @Test
    void commonAndTooLongPasswordsAreRejectedOnRegister() throws Exception {
        for (String bad : new String[] {"Password123", "a".repeat(129)}) {
            mockMvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content("""
                {"username":"weak1","email":"weak1@example.com","fullname":"Weak User",
                 "password":"%1$s","confirmPassword":"%1$s"}""".formatted(bad)))
                .andExpect(status().isBadRequest());
        }
        assertThat(userRepository.findByUsername("weak1")).isEmpty();
    }
}
