package com.forum.user;

import com.forum.shared.error.ForbiddenException;
import com.forum.shared.error.TooManyRequestsException;
import com.forum.shared.event.EnableRequested;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AccountServiceTest {

    @Mock UserService userService;
    @Mock UserRepository userRepository;
    @Mock UserMapper userMapper;
    @Mock ApplicationEventPublisher events;
    @InjectMocks AccountService service;

    private User user;
    private User admin;

    @BeforeEach
    void setUp() {
        user = new User("u", "u@example.com", "x", UserRole.USER);
        user.setId(5L);
        admin = new User("a", "a@example.com", "x", UserRole.ADMIN);
        admin.setId(1L);
        when(userService.getCurrentUserEntity()).thenReturn(user);
        lenient().when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    @Test
    void selfDisableThenSelfEnable() {
        service.disable();
        assertThat(user.getEnabled()).isFalse();
        assertThat(user.isSelfDisabled()).isTrue();
        assertThat(user.getDisabledAt()).isNotNull();

        service.enable();
        assertThat(user.getEnabled()).isTrue();
        assertThat(user.getDisabledBy()).isNull();
    }

    @Test
    void adminCannotSelfDisable() {
        user.setRole(UserRole.ADMIN);
        assertThatThrownBy(() -> service.disable()).isInstanceOf(ForbiddenException.class);
    }

    @Test
    void adminDisabledUserCannotSelfEnable() {
        user.setEnabled(false);
        user.setDisabledBy(admin);

        assertThatThrownBy(() -> service.enable()).isInstanceOf(ForbiddenException.class);
        assertThat(user.getEnabled()).isFalse();
    }

    @Test
    void enableRequestIsRecordedAndPublishedOnce() {
        user.setEnabled(false);
        user.setDisabledBy(admin);

        service.requestEnable();

        assertThat(user.getEnableRequestedAt()).isNotNull();
        verify(events).publishEvent(new EnableRequested(5L));
    }

    @Test
    void secondRequestWithin24HoursIsRejectedButAllowedAfter() {
        user.setEnabled(false);
        user.setDisabledBy(admin);
        user.setEnableRequestedAt(Instant.now().minus(23, ChronoUnit.HOURS));

        assertThatThrownBy(() -> service.requestEnable()).isInstanceOf(TooManyRequestsException.class);
        verify(events, never()).publishEvent(any(Object.class));

        user.setEnableRequestedAt(Instant.now().minus(25, ChronoUnit.HOURS));
        service.requestEnable();
        verify(events).publishEvent(new EnableRequested(5L));
    }

    @Test
    void selfDisabledOrEnabledUsersDoNotNeedARequest() {
        assertThatThrownBy(() -> service.requestEnable()).isInstanceOf(ForbiddenException.class);

        user.setEnabled(false);
        user.setDisabledBy(user);
        assertThatThrownBy(() -> service.requestEnable()).isInstanceOf(ForbiddenException.class);
    }
}
