package com.forum.user;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SettingServiceTest {

    @Mock
    private UserService userService;

    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private SettingService settingService;

    private User user;

    @BeforeEach
    void setUp() {
        user = new User("testuser", "test@example.com", "secret", UserRole.USER);
        user.setId(1L);
        user.setPreferredLanguage("en");
    }

    @Test
    void getSettings_returnsCurrentUserPreferences() {
        when(userService.getCurrentUserEntity()).thenReturn(user);

        UserSettingsResponse response = settingService.getSettings();

        assertThat(response.preferredLanguage()).isEqualTo("en");
    }

    @Test
    void updateSettings_changesPreferredLanguage() {
        when(userService.getCurrentUserEntity()).thenReturn(user);

        UserSettingsResponse response = settingService.updateSettings(
            new UpdateUserSettingsRequest("vi"));

        assertThat(response.preferredLanguage()).isEqualTo("vi");
        assertThat(user.getPreferredLanguage()).isEqualTo("vi");
        verify(userRepository).save(user);
    }

    @Test
    void updateSettings_leavesLanguageUntouchedWhenOmitted() {
        when(userService.getCurrentUserEntity()).thenReturn(user);

        UserSettingsResponse response = settingService.updateSettings(new UpdateUserSettingsRequest(null));

        assertThat(response.preferredLanguage()).isEqualTo("en");
        assertThat(user.getPreferredLanguage()).isEqualTo("en");
    }
}
