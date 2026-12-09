package com.forum.notification;

import com.forum.user.User;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import lombok.NoArgsConstructor;
import lombok.ToString;

import java.time.Instant;

@Entity
@Table(
    name = "notifications",
    indexes = {
        @Index(name = "idx_notif_recipient_read_created", columnList = "recipient_id, is_read, created_at")
    }
)
@Getter
@Setter
@NoArgsConstructor
public class Notification {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ToString.Exclude
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "recipient_id", nullable = false)
    private User recipient;

    @ToString.Exclude
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "actor_id", nullable = false)
    private User actor;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    private NotificationKind kind;

    @Column(nullable = false, length = 500)
    private String message;

    private Long threadId;

    @Column(length = 255)
    private String threadTitle;

    private Long commentId;

    @Column(name = "is_read", nullable = false)
    private Boolean read = false;

    @Column(nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    /** Identity equality: two instances are the same row when they share a non-null id. */
    @Override
    public boolean equals(Object other) {
        return this == other || (other instanceof Notification that && id != null && id.equals(that.getId()));
    }

    @Override
    public int hashCode() {
        return Notification.class.hashCode();
    }
}
