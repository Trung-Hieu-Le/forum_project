package com.forum.comment;

import com.forum.thread.ForumThread;
import com.forum.user.User;
import com.forum.user.UserRole;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Entity
@Table(name = "comments")
@Getter
@Setter
@NoArgsConstructor
public class Comment {
    public static final int BODY_MIN = 1;
    /** Rich-text body: the column is LONGTEXT, so this is an input rule, not a column length. */
    public static final int BODY_MAX = 5_000;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Version
    private Long version;

    @Column(nullable = false, columnDefinition = "LONGTEXT")
    private String body;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "thread_id", nullable = false)
    private ForumThread thread;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User createdBy;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "parent_comment_id")
    private Comment parentComment;

    @Column(nullable = false)
    private Instant createdAt = Instant.now();

    @Column(nullable = false)
    private Instant updatedAt = Instant.now();

    @Column(nullable = false)
    private Boolean deleted = false;

    @Column(nullable = false)
    private Boolean visible = true;

    /** Role of the staff member who hid this (null: hidden by the author, or not hidden). */
    @Enumerated(EnumType.STRING)
    @Column(name = "hidden_by_role")
    private UserRole hiddenByRole;

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = Instant.now();
    }

    /** Identity equality: two instances are the same row when they share a non-null id. */
    @Override
    public boolean equals(Object other) {
        return this == other || (other instanceof Comment that && id != null && id.equals(that.getId()));
    }

    @Override
    public int hashCode() {
        return Comment.class.hashCode();
    }
}
