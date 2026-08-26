package com.forum.service;

import com.forum.dto.response.TopicResponse;
import com.forum.dto.response.ThreadResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.List;

public interface TopicService {
    List<TopicResponse> getAllTopics();
    TopicResponse getTopicById(Long id);
    Page<ThreadResponse> getTopicThreads(Long topicId, Pageable pageable);
}
