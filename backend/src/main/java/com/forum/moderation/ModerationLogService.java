package com.forum.moderation;

import com.forum.shared.error.ResourceNotFoundException;
import com.forum.user.User;
import com.forum.user.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Slf4j
@Transactional
public class ModerationLogService {

    private final ModerationLogRepository moderationLogRepository;
    private final UserRepository userRepository;

    public void log(Long actorId, ModerationAction action, ModerationTargetType targetType, Long targetId, String reason) {
        User actor = userRepository.findById(actorId)
            .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        ModerationLog entry = new ModerationLog();
        entry.setActor(actor);
        entry.setAction(action);
        entry.setTargetType(targetType);
        entry.setTargetId(targetId);
        entry.setReason(reason);
        moderationLogRepository.save(entry);

        log.debug("Moderation log saved: action={}, targetType={}, targetId={}", action, targetType, targetId);
    }
}
