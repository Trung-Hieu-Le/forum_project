package com.forum.user;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
class SettingService {

    private final UserService userService;
    private final UserRepository userRepository;

    @Transactional(readOnly = true)
    public UserSettingsResponse getSettings() {
        return toResponse(userService.getCurrentUserEntity());
    }

    @Transactional
    public UserSettingsResponse updateSettings(UpdateUserSettingsRequest request) {
        User user = userService.getCurrentUserEntity();

        if (request.preferredLanguage() != null) {
            user.setPreferredLanguage(request.preferredLanguage());
        }

        userRepository.save(user);
        return toResponse(user);
    }

    private UserSettingsResponse toResponse(User user) {
        return UserSettingsResponse.builder()
            .preferredLanguage(user.getPreferredLanguage())
            .build();
    }
}
