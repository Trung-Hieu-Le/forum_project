package com.forum.bootstrap;

import com.forum.user.User;
import com.forum.user.UserRepository;
import com.forum.user.UserRole;

import com.forum.support.TestProperties;
import com.forum.topic.TopicRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class DataInitializerTest {

    @Mock UserRepository userRepository;
    @Mock TopicRepository topicRepository;
    @Mock PasswordEncoder passwordEncoder;

    private final DataInitializer initializer = new DataInitializer();

    @BeforeEach
    void setUp() {
        lenient().when(passwordEncoder.encode(anyString())).thenAnswer(inv -> "enc(" + inv.getArgument(0) + ")");
        lenient().when(topicRepository.findByName(anyString())).thenReturn(Optional.empty());
    }

    private void run(String profile, String adminPassword) throws Exception {
        MockEnvironment env = new MockEnvironment();
        env.setActiveProfiles(profile);
        initializer.initData(userRepository, topicRepository, passwordEncoder, env,
            TestProperties.appWithSeedAdminPassword(adminPassword)).run();
    }

    @Test
    void dockerProfileSeedsNoUserWithoutConfiguredPassword() throws Exception {
        run("docker", "");

        verify(userRepository, never()).save(any(User.class));
        verify(topicRepository, atLeastOnce()).save(any());
    }

    @Test
    void dockerProfileSeedsOnlyAdminWithConfiguredPassword() throws Exception {
        run("docker", "a-long-random-password");

        ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(saved.capture());
        assertThat(saved.getValue().getRole()).isEqualTo(UserRole.ADMIN);
        assertThat(saved.getValue().getPassword()).isEqualTo("enc(a-long-random-password)");
    }

    @Test
    void dockerProfileRejectsShortAdminPassword() {
        assertThatThrownBy(() -> run("docker", "admin123")).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void devProfileSeedsDemoAccounts() throws Exception {
        run("dev", "");

        verify(userRepository, org.mockito.Mockito.times(3)).save(any(User.class));
    }
}
