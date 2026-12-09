package com.forum.thread;

import com.forum.topic.Topic;
import com.forum.user.User;
import com.forum.user.UserRole;
import jakarta.persistence.*;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Entity
@Table(name = "threads")
@Getter
@Setter
@NoArgsConstructor
public class ForumThread {
    public static final int TITLE_MIN = 3;
    public static final int TITLE_MAX = 255;
    public static final int BODY_MIN = 10;
    /** Rich-text body: the column is LONGTEXT, so this is an input rule, not a column length. */
    public static final int BODY_MAX = 50_000;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Version
    private Long version;

    @Size(max = TITLE_MAX)
    @Column(nullable = false, length = TITLE_MAX)
    private String title;

    @Column(nullable = false, columnDefinition = "LONGTEXT")
    private String body;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User createdBy;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "topic_id", nullable = false)
    private Topic topic;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ThreadStatus status = ThreadStatus.ACTIVE;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Visibility visibility = Visibility.PUBLIC;

    /** At most one pinned thread per topic (unique {@code pin_slot} in the database). */
    @Column(nullable = false)
    private Boolean pinned = false;

    /** A pin only makes sense on a listed, public thread: call after any change to status or visibility. */
    public void dropPinIfNotPinnable() {
        if (Boolean.TRUE.equals(pinned) && (!status.isListed() || visibility != Visibility.PUBLIC)) {
            pinned = false;
        }
    }

    /** Role of the staff member who hid this (null: hidden by the author, or not hidden). */
    @Enumerated(EnumType.STRING)
    @Column(name = "hidden_by_role")
    private UserRole hiddenByRole;

    @Column(nullable = false)
    private Long commentCount = 0L;

    @Column(nullable = false)
    private Long viewCount = 0L;

    @Column(nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @Column(nullable = false)
    private Instant updatedAt = Instant.now();

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = Instant.now();
    }

    /** Identity equality: two instances are the same row when they share a non-null id. */
    @Override
    public boolean equals(Object other) {
        return this == other || (other instanceof ForumThread that && id != null && id.equals(that.getId()));
    }

    @Override
    public int hashCode() {
        return ForumThread.class.hashCode();
    }
}
