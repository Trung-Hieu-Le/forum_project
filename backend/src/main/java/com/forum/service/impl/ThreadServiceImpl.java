package com.forum.service.impl;

import com.forum.dto.request.ThreadCreateRequest;
import com.forum.dto.request.ThreadUpdateRequest;
import com.forum.dto.response.ThreadResponse;
import com.forum.entity.Thread;
import com.forum.entity.Topic;
import com.forum.entity.User;
import com.forum.enums.ThreadStatus;
import com.forum.enums.Visibility;
import com.forum.exception.ResourceNotFoundException;
import com.forum.exception.ValidationException;
import com.forum.repository.ThreadRepository;
import com.forum.repository.TopicRepository;
import com.forum.repository.UserRepository;
import com.forum.security.ThreadAuthorizationHelper;
import com.forum.service.ThreadService;
import com.forum.service.mapper.ThreadMapper;
import com.forum.util.HtmlSanitizer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Slf4j
@Transactional
public class ThreadServiceImpl implements ThreadService {
    private final ThreadRepository threadRepository;
    private final TopicRepository topicRepository;
    private final UserRepository userRepository;
    private final ThreadMapper threadMapper;
    private final ThreadAuthorizationHelper threadAuthorizationHelper;

    @Override
    @Transactional(readOnly = true)
    public Page<ThreadResponse> getThreads(Pageable pageable, Long userId) {
        log.debug("Fetching threads with pagination: page={}, size={}",
            pageable.getPageNumber(), pageable.getPageSize());

        boolean isAdmin = threadAuthorizationHelper.isAdmin(userId);
        Page<Thread> threads = threadRepository.findVisibleThreads(
            ThreadStatus.ACTIVE,
            Visibility.PUBLIC,
            userId,
            isAdmin,
            pageable
        );
        return threads.map(threadMapper::toResponse);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<ThreadResponse> searchThreads(String keyword, Pageable pageable, Long userId) {
        log.debug("Searching threads with keyword: {}", keyword);

        if (keyword == null || keyword.trim().isEmpty()) {
            return getThreads(pageable, userId);
        }

        boolean isAdmin = threadAuthorizationHelper.isAdmin(userId);
        Page<Thread> threads = threadRepository.searchVisibleByKeyword(
            keyword.trim(),
            ThreadStatus.ACTIVE,
            Visibility.PUBLIC,
            userId,
            isAdmin,
            pageable
        );
        return threads.map(threadMapper::toResponse);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<ThreadResponse> getThreadsByTopic(Long topicId, Pageable pageable, Long userId) {
        log.debug("Fetching threads by topic: topicId={}", topicId);

        topicRepository.findById(topicId)
            .orElseThrow(() -> new ResourceNotFoundException("Topic not found"));

        boolean isAdmin = threadAuthorizationHelper.isAdmin(userId);
        Page<Thread> threads = threadRepository.findVisibleThreadsByTopic(
            topicId,
            ThreadStatus.ACTIVE,
            Visibility.PUBLIC,
            userId,
            isAdmin,
            pageable
        );
        return threads.map(threadMapper::toResponse);
    }

    @Override
    public ThreadResponse getThreadById(Long id, Long userId) {
        log.debug("Fetching thread by id: {}", id);
        Thread thread = threadAuthorizationHelper.requireReadableThread(id, userId);
        incrementViewCount(id);
        Long views = thread.getViewCount() == null ? 0L : thread.getViewCount();
        thread.setViewCount(views + 1);
        return threadMapper.toResponse(thread);
    }

    @Transactional
    protected void incrementViewCount(Long id) {
        threadRepository.incrementViewCount(id);
    }

    @Override
    public ThreadResponse createThread(ThreadCreateRequest request, Long userId) {
        log.info("Creating thread for user: userId={}", userId);

        User user = userRepository.findById(userId)
            .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        Topic topic = topicRepository.findById(request.getTopicId())
            .orElseThrow(() -> new ResourceNotFoundException("Topic not found"));

        Thread thread = new Thread();
        thread.setTitle(request.getTitle().trim());
        String body = HtmlSanitizer.sanitize(request.getBody());
        if (HtmlSanitizer.isBlankContent(body)) {
            throw new ValidationException("thread.body.notBlank");
        }
        thread.setBody(body);
        thread.setCreatedBy(user);
        thread.setTopic(topic);
        thread.setVisibility(request.getVisibility());
        thread.setStatus(ThreadStatus.ACTIVE);
        thread.setCommentCount(0L);
        thread.setViewCount(0L);

        Thread saved = threadRepository.save(thread);
        topicRepository.incrementThreadCount(topic.getId());

        log.info("Thread created successfully: id={}", saved.getId());
        return threadMapper.toResponse(saved);
    }

    @Override
    public ThreadResponse updateThread(Long id, ThreadUpdateRequest request, Long userId) {
        log.info("Updating thread: id={}, userId={}", id, userId);

        Thread thread = threadRepository.findById(id)
            .orElseThrow(() -> new ResourceNotFoundException("Thread not found"));

        threadAuthorizationHelper.requireActiveThread(thread);
        threadAuthorizationHelper.requireOwnerOrAdmin(thread, userId,
            "error.access.denied");

        thread.setTitle(request.getTitle().trim());
        String body = HtmlSanitizer.sanitize(request.getBody());
        if (HtmlSanitizer.isBlankContent(body)) {
            throw new ValidationException("thread.body.notBlank");
        }
        thread.setBody(body);
        thread.setVisibility(request.getVisibility());

        Thread updated = threadRepository.save(thread);
        log.info("Thread updated successfully: id={}", id);
        return threadMapper.toResponse(updated);
    }

    @Override
    public void deleteThread(Long id, Long userId) {
        log.info("Deleting thread: id={}, userId={}", id, userId);

        Thread thread = threadRepository.findById(id)
            .orElseThrow(() -> new ResourceNotFoundException("Thread not found"));

        threadAuthorizationHelper.requireOwnerOrAdmin(thread, userId,
            "error.access.denied");

        if (thread.getStatus() == ThreadStatus.DELETED) {
            return;
        }

        thread.setStatus(ThreadStatus.DELETED);
        threadRepository.save(thread);
        topicRepository.decrementThreadCount(thread.getTopic().getId());

        log.info("Thread deleted successfully: id={}", id);
    }

    @Override
    public ThreadResponse toggleThreadVisibility(Long id, Long userId) {
        log.info("Toggling thread visibility: id={}, userId={}", id, userId);

        Thread thread = threadRepository.findById(id)
            .orElseThrow(() -> new ResourceNotFoundException("Thread not found"));

        threadAuthorizationHelper.requireActiveThread(thread);
        threadAuthorizationHelper.requireOwnerOrAdmin(thread, userId,
            "error.access.denied");

        thread.setVisibility(
            thread.getVisibility() == Visibility.PUBLIC ? Visibility.PRIVATE : Visibility.PUBLIC
        );

        Thread updated = threadRepository.save(thread);
        log.info("Thread visibility toggled: id={}, visibility={}", id, updated.getVisibility());
        return threadMapper.toResponse(updated);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<ThreadResponse> getUserThreads(Long profileUserId, Pageable pageable, Long callerUserId) {
        log.debug("Fetching user threads: profileUserId={}, callerUserId={}", profileUserId, callerUserId);

        userRepository.findById(profileUserId)
            .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        boolean isAdmin = threadAuthorizationHelper.isAdmin(callerUserId);
        Page<Thread> threads = threadRepository.findVisibleThreadsByCreatedBy(
            profileUserId,
            ThreadStatus.ACTIVE,
            Visibility.PUBLIC,
            callerUserId,
            isAdmin,
            pageable
        );
        return threads.map(threadMapper::toResponse);
    }
}
