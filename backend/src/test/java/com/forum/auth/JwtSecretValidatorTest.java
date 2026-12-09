package com.forum.auth;

import com.forum.support.TestProperties;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.env.MockEnvironment;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtSecretValidatorTest {

    private static final String STRONG = "q8Zr3vN1xT0pLw5cJm7YbHk2sDfG9aEu4oRiXe6VtBn=";

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {
        "short",
        "forum_secret_key_change_in_production_this_must_be_at_least_256_bits_long",
        "default_dev_key_minimum_32_characters_for_dev_only_change_in_prod",
        "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"
    })
    void rejectsMissingShortPlaceholderOrLowEntropySecrets(String secret) {
        assertThatThrownBy(() -> JwtSecretValidator.validate(secret)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void acceptsStrongRandomSecret() {
        assertThatCode(() -> JwtSecretValidator.validate(STRONG)).doesNotThrowAnyException();
    }

    @Test
    void devProfileMayUseDevelopmentKey() {
        MockEnvironment env = new MockEnvironment();
        env.setActiveProfiles("dev");
        JwtSecretValidator validator =
            new JwtSecretValidator(
                TestProperties.jwt("default_dev_key_minimum_32_characters_for_dev_only_change_in_prod"), env);
        assertThatCode(validator::validateOnStartup).doesNotThrowAnyException();
    }

    @Test
    void dockerProfileRejectsSampleSecret() {
        MockEnvironment env = new MockEnvironment();
        env.setActiveProfiles("docker");
        JwtSecretValidator validator = new JwtSecretValidator(TestProperties.jwt("forum_secret_key_change_in_production_xx"), env);
        assertThatThrownBy(validator::validateOnStartup).isInstanceOf(IllegalStateException.class);
    }
}
