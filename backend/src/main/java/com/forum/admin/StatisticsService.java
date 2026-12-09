package com.forum.admin;

import com.forum.comment.CommentRepository;
import com.forum.thread.ThreadRepository;
import com.forum.thread.ThreadStatus;
import com.forum.topic.TopicRepository;
import com.forum.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
class StatisticsService {

    private final UserRepository userRepository;
    private final ThreadRepository threadRepository;
    private final CommentRepository commentRepository;
    private final TopicRepository topicRepository;

    public DashboardStatsResponse getDashboardStats() {
        long activeThreads = threadRepository.countByStatus(ThreadStatus.ACTIVE);
        long lockedThreads = threadRepository.countByStatus(ThreadStatus.LOCKED);
        long deletedThreads = threadRepository.countByStatus(ThreadStatus.DELETED);

        return DashboardStatsResponse.builder()
            .totalUsers(userRepository.count())
            .totalThreads(activeThreads + lockedThreads + deletedThreads
                + threadRepository.countByStatus(ThreadStatus.ARCHIVED))
            .activeThreads(activeThreads)
            .lockedThreads(lockedThreads)
            .deletedThreads(deletedThreads)
            .totalComments(commentRepository.countByDeletedFalse())
            .hiddenComments(commentRepository.countByVisibleFalseAndDeletedFalse())
            .totalTopics(topicRepository.count())
            .build();
    }
}
