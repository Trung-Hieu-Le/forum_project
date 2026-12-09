package com.forum.admin;

import com.forum.comment.CommentRepository;
import com.forum.thread.ThreadRepository;
import com.forum.thread.ThreadStatus;
import com.forum.topic.TopicRepository;
import com.forum.user.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class StatisticsServiceTest {

    @Mock
    private UserRepository userRepository;
    @Mock
    private ThreadRepository threadRepository;
    @Mock
    private CommentRepository commentRepository;
    @Mock
    private TopicRepository topicRepository;

    @InjectMocks
    private StatisticsService statisticsService;

    @Test
    void getDashboardStats_returnsAggregatedCounts() {
        when(userRepository.count()).thenReturn(5L);
        when(threadRepository.countByStatus(ThreadStatus.ACTIVE)).thenReturn(10L);
        when(threadRepository.countByStatus(ThreadStatus.LOCKED)).thenReturn(2L);
        when(threadRepository.countByStatus(ThreadStatus.DELETED)).thenReturn(1L);
        when(threadRepository.countByStatus(ThreadStatus.ARCHIVED)).thenReturn(0L);
        when(commentRepository.countByDeletedFalse()).thenReturn(20L);
        when(commentRepository.countByVisibleFalseAndDeletedFalse()).thenReturn(3L);
        when(topicRepository.count()).thenReturn(4L);

        DashboardStatsResponse stats = statisticsService.getDashboardStats();

        assertThat(stats.totalUsers()).isEqualTo(5L);
        assertThat(stats.totalThreads()).isEqualTo(13L);
        assertThat(stats.activeThreads()).isEqualTo(10L);
        assertThat(stats.hiddenComments()).isEqualTo(3L);
        assertThat(stats.totalTopics()).isEqualTo(4L);
    }
}
