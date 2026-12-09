package com.forum.thread;

import com.forum.support.IntegrationTestBase;
import com.forum.topic.Topic;
import com.forum.topic.TopicRepository;
import com.forum.user.User;
import com.forum.user.UserRepository;
import com.forum.user.UserRole;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** A user typing {@code %} or {@code _} searches for that character, not for "anything". Real MySQL. */
class ThreadSearchEscapeTest extends IntegrationTestBase {

    @Autowired ThreadRepository threads;
    @Autowired TopicRepository topics;
    @Autowired UserRepository users;

    @Test
    void escapeLikeNeutralisesWildcards() {
        assertThat(ThreadQueryService.escapeLike("100%_done!")).isEqualTo("100!%!_done!!");
    }

    @Test
    void percentSignOnlyMatchesTitlesContainingIt() {
        User author = new User("esc_user", "esc@example.com", "hash", UserRole.USER);
        author.setFullname("Esc User");
        User user = users.save(author);
        Topic topic = new Topic();
        topic.setName("esc-topic");
        topic = topics.save(topic);
        save(user, topic, "Sale 50% off");
        save(user, topic, "Plain title");

        List<String> hits = threads.searchVisibleByKeyword(ThreadQueryService.escapeLike("50%"),
                List.of(ThreadStatus.ACTIVE), Visibility.PUBLIC, user.getId(), false, PageRequest.of(0, 10))
            .map(ForumThread::getTitle).getContent();
        List<String> wildcard = threads.searchVisibleByKeyword(ThreadQueryService.escapeLike("%"),
                List.of(ThreadStatus.ACTIVE), Visibility.PUBLIC, user.getId(), false, PageRequest.of(0, 10))
            .map(ForumThread::getTitle).getContent();

        assertThat(hits).containsExactly("Sale 50% off");
        assertThat(wildcard).containsExactly("Sale 50% off");
    }

    private void save(User user, Topic topic, String title) {
        ForumThread t = new ForumThread();
        t.setTitle(title);
        t.setBody("<p>body body body</p>");
        t.setCreatedBy(user);
        t.setTopic(topic);
        t.setVisibility(Visibility.PUBLIC);
        t.setStatus(ThreadStatus.ACTIVE);
        t.setCommentCount(0L);
        t.setViewCount(0L);
        threads.save(t);
    }
}
