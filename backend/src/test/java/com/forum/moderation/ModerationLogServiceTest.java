package com.forum.moderation;

import com.forum.user.User;
import com.forum.user.UserRepository;
import com.forum.user.UserRole;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ModerationLogServiceTest {

    @Mock
    private ModerationLogRepository moderationLogRepository;
    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private ModerationLogService moderationLogService;

    private User actor;

    @BeforeEach
    void setUp() {
        actor = new User("admin", "admin@forum.com", "secret", UserRole.ADMIN);
        actor.setId(1L);
    }

    @Test
    void log_persistsModerationEntry() {
        when(userRepository.findById(1L)).thenReturn(Optional.of(actor));
        when(moderationLogRepository.save(any(ModerationLog.class))).thenAnswer(inv -> inv.getArgument(0));

        moderationLogService.log(
            1L,
            ModerationAction.HIDE_THREAD,
            ModerationTargetType.THREAD,
            99L,
            "test"
        );

        ArgumentCaptor<ModerationLog> captor = ArgumentCaptor.forClass(ModerationLog.class);
        verify(moderationLogRepository).save(captor.capture());
        ModerationLog saved = captor.getValue();
        assertThat(saved.getAction()).isEqualTo(ModerationAction.HIDE_THREAD);
        assertThat(saved.getTargetId()).isEqualTo(99L);
        assertThat(saved.getActor().getId()).isEqualTo(1L);
    }
}
