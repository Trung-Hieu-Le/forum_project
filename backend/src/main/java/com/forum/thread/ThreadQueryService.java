package com.forum.thread;

import com.forum.shared.error.ResourceNotFoundException;
import com.forum.topic.TopicRepository;
import com.forum.user.User;
import com.forum.user.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Read side of threads: feeds, detail, search. Writes live in {@link ThreadService}. */
@Service
@RequiredArgsConstructor
@Slf4j
@Transactional(readOnly = true)
class ThreadQueryService {
    private final ThreadRepository threadRepository;
    private final TopicRepository topicRepository;
    private final UserRepository userRepository;
    private final ThreadMapper threadMapper;
    private final ThreadPolicy threadPolicy;
    private final CacheManager cacheManager;
    private final ThreadViewCounter viewCounter;
    private final ThreadSearchIndex searchIndex;

    public Page<ThreadResponse> getThreads(Pageable pageable, Long userId) {
        log.debug("Fetching threads with pagination: page={}, size={}",
            pageable.getPageNumber(), pageable.getPageSize());

        String cacheKey = feedCacheKey(pageable, userId);
        Cache cache = cacheManager.getCache("threadFeed");
        if (cache != null) {
            ThreadFeedCacheValue hit = cache.get(cacheKey, ThreadFeedCacheValue.class);
            if (hit != null && hit.content() != null) {
                return new PageImpl<>(hit.content(), pageable, hit.totalElements());
            }
        }

        boolean isStaff = threadPolicy.isStaff(userId);
        Page<ForumThread> threads = threadRepository.findVisibleThreads(
            ThreadStatus.LISTED,
            Visibility.PUBLIC,
            userId,
            isStaff,
            pageable
        );
        Page<ThreadResponse> page = threads.map(threadMapper::toResponse);
        if (cache != null) {
            cache.put(cacheKey, new ThreadFeedCacheValue(page.getContent(), page.getTotalElements()));
        }
        return page;
    }

    private String feedCacheKey(Pageable pageable, Long userId) {
        String viewer = threadPolicy.isStaff(userId) ? "staff" : String.valueOf(userId);
        String sort = pageable.getSort().stream()
            .map(order -> order.getProperty() + ":" + order.getDirection())
            .collect(Collectors.joining(","));
        if (sort.isBlank()) {
            sort = Sort.unsorted().toString();
        }
        return viewer + ":" + pageable.getPageNumber() + ":" + pageable.getPageSize() + ":" + sort;
    }

    /** Makes {@code %} and {@code _} typed by the user match themselves (the query declares {@code !} as escape). */
    static String escapeLike(String keyword) {
        return keyword.replace("!", "!!").replace("%", "!%").replace("_", "!_");
    }

    public Page<ThreadResponse> searchThreads(String keyword, Pageable pageable, Long userId) {
        log.debug("Searching threads with keyword: {}", keyword);

        if (keyword == null || keyword.trim().isEmpty()) {
            return getThreads(pageable, userId);
        }

        boolean isStaff = threadPolicy.isStaff(userId);
        Optional<Page<ThreadResponse>> indexed = searchViaIndex(keyword.trim(), pageable, userId, isStaff);
        if (indexed.isPresent()) {
            return indexed.get();
        }
        Page<ForumThread> threads = threadRepository.searchVisibleByKeyword(
            escapeLike(keyword.trim()),
            ThreadStatus.LISTED,
            Visibility.PUBLIC,
            userId,
            isStaff,
            pageable
        );
        return threads.map(threadMapper::toResponse);
    }

    /**
     * Full-text search through Elasticsearch, ranked by relevance. The index is only a list of ids: rows are
     * loaded from MySQL and the visibility rule is applied again, so a document that is stale (a thread hidden
     * or deleted a moment ago) can never leak. Empty when the index is unavailable.
     */
    private Optional<Page<ThreadResponse>> searchViaIndex(String keyword, Pageable pageable, Long userId, boolean isStaff) {
        return searchIndex.searchThreadIds(keyword, userId, isStaff, pageable)
            // An empty index (not reindexed yet, or the thread is not indexed yet) is no answer: use the database.
            .filter(ids -> ids.getTotalElements() > 0)
            .flatMap(ids -> {
                Map<Long, ForumThread> byId = threadRepository.findByIdIn(ids.getContent()).stream()
                    .collect(Collectors.toMap(ForumThread::getId, Function.identity()));
                List<ThreadResponse> content = ids.getContent().stream()
                    .map(byId::get)
                    .filter(t -> t != null && ThreadStatus.LISTED.contains(t.getStatus())
                        && (isStaff || t.getVisibility() == Visibility.PUBLIC || t.getCreatedBy().getId().equals(userId)))
                    .map(threadMapper::toResponse)
                    .toList();
                // A stale entry would leave this page short while the total still counts it, so pagination would
                // lie; answer from the database instead, which is always consistent.
                return content.size() == ids.getContent().size()
                    ? Optional.of(new PageImpl<>(content, pageable, ids.getTotalElements()))
                    : Optional.empty();
            });
    }

    public Page<ThreadResponse> getThreadsByTopic(Long topicId, Pageable pageable, Long userId) {
        log.debug("Fetching threads by topic: topicId={}", topicId);

        topicRepository.findById(topicId)
            .orElseThrow(() -> new ResourceNotFoundException("Topic not found"));

        boolean isStaff = threadPolicy.isStaff(userId);
        Page<ForumThread> threads = threadRepository.findVisibleThreadsByTopic(
            topicId,
            ThreadStatus.LISTED,
            Visibility.PUBLIC,
            userId,
            isStaff,
            pageable
        );
        return threads.map(threadMapper::toResponse);
    }

    /** @param viewer who is looking ("u:{id}" or "ip:{addr}"): the same viewer counts once per window */
    public ThreadResponse getThreadById(Long id, Long userId, String viewer) {
        log.debug("Fetching thread by id: {}", id);
        ForumThread thread = threadPolicy.requireReadableThread(id, userId);
        ThreadResponse cached = cachedThreadDetail(id, thread);
        boolean counted = viewCounter.record(id, viewer);
        long views = thread.getViewCount() == null ? 0L : thread.getViewCount();
        return cached.toBuilder().viewCount(counted ? views + 1 : views).build();
    }

    private ThreadResponse cachedThreadDetail(Long id, ForumThread thread) {
        Cache cache = cacheManager.getCache(ThreadDetailCache.NAME);
        if (cache != null) {
            ThreadResponse hit = cache.get(id, ThreadResponse.class);
            if (hit != null) {
                return hit;
            }
        }
        ThreadResponse mapped = threadMapper.toResponse(thread);
        if (cache != null) {
            cache.put(id, mapped);
        }
        return mapped;
    }

    public Page<ThreadResponse> getUserThreads(Long profileUserId, Pageable pageable, Long callerUserId) {
        log.debug("Fetching user threads: profileUserId={}, callerUserId={}", profileUserId, callerUserId);

        User profileUser = userRepository.findById(profileUserId)
            .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        boolean isStaff = threadPolicy.isStaff(callerUserId);
        // A disabled or deleted user's profile shows only a banner: no content for anyone but staff.
        if ((profileUser.isDeleted() || Boolean.FALSE.equals(profileUser.getEnabled())) && !isStaff) {
            return Page.empty(pageable);
        }
        Page<ForumThread> threads = threadRepository.findVisibleThreadsByCreatedBy(
            profileUserId,
            ThreadStatus.LISTED,
            Visibility.PUBLIC,
            callerUserId,
            isStaff,
            pageable
        );
        return threads.map(threadMapper::toResponse);
    }
}
