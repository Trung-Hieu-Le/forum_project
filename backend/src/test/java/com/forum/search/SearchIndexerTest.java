package com.forum.search;

import com.forum.comment.Comment;
import com.forum.comment.CommentRepository;
import com.forum.thread.ForumThread;
import com.forum.thread.ThreadRepository;
import com.forum.thread.ThreadStatus;
import com.forum.thread.Visibility;
import com.forum.topic.Topic;
import com.forum.user.User;
import com.forum.user.UserRole;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.elasticsearch.core.ElasticsearchOperations;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyIterable;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SearchIndexerTest {

    @Mock
    private SearchDocumentRepository searchDocumentRepository;
    @Mock
    private ThreadRepository threadRepository;
    @Mock
    private CommentRepository commentRepository;
    @Mock
    private ElasticsearchOperations elasticsearchOperations;

    @InjectMocks
    private SearchIndexer searchIndexer;

    private ForumThread thread;
    private Comment comment;

    @BeforeEach
    void setUp() {
        User author = new User("alice", "alice@forum.com", "secret", UserRole.USER);
        author.setId(7L);
        Topic topic = new Topic();
        topic.setName("General");

        thread = new ForumThread();
        thread.setId(1L);
        thread.setTitle("Title");
        thread.setBody("<p>Body</p>");
        thread.setCreatedBy(author);
        thread.setTopic(topic);
        thread.setVisibility(Visibility.PUBLIC);
        thread.setStatus(ThreadStatus.ACTIVE);

        comment = new Comment();
        comment.setId(10L);
        comment.setBody("<p>Reply</p>");
        comment.setCreatedBy(author);
        comment.setThread(thread);
        comment.setVisible(true);
        comment.setDeleted(false);
    }

    @Test
    @SuppressWarnings("unchecked")
    void indexThread_refreshesCommentDocumentsWithNewThreadState() {
        thread.setStatus(ThreadStatus.LOCKED);
        thread.setVisibility(Visibility.PRIVATE);
        when(threadRepository.findByIdWithDetails(1L)).thenReturn(Optional.of(thread));
        when(commentRepository.findActiveByThreadIdForSearch(1L)).thenReturn(List.of(comment));

        searchIndexer.indexThread(1L);

        ArgumentCaptor<Iterable<SearchDocument>> captor = ArgumentCaptor.forClass(Iterable.class);
        verify(searchDocumentRepository).saveAll(captor.capture());
        List<SearchDocument> docs = new ArrayList<>();
        captor.getValue().forEach(docs::add);
        assertThat(docs).singleElement().satisfies(doc -> {
            assertThat(doc.getId()).isEqualTo("comment-10");
            assertThat(doc.getStatus()).isEqualTo("LOCKED");
            assertThat(doc.getVisibility()).isEqualTo("PRIVATE");
        });
    }

    @Test
    void indexThread_deletedThreadIsRemovedWithItsComments() {
        thread.setStatus(ThreadStatus.DELETED);
        when(threadRepository.findByIdWithDetails(1L)).thenReturn(Optional.of(thread));

        searchIndexer.indexThread(1L);

        verify(searchDocumentRepository).deleteById("thread-1");
        verify(searchDocumentRepository).deleteByThreadId(1L);
        verify(searchDocumentRepository, never()).save(any());
        verify(searchDocumentRepository, never()).saveAll(anyIterable());
    }

    @Test
    void indexComment_onDeletedThreadRemovesCommentDocument() {
        thread.setStatus(ThreadStatus.DELETED);
        when(commentRepository.findByIdWithSearchGraph(10L)).thenReturn(Optional.of(comment));

        searchIndexer.indexComment(10L);

        verify(searchDocumentRepository).deleteById("comment-10");
        verify(searchDocumentRepository, never()).save(any());
    }
}
