package com.forum.entity;

import com.forum.enums.InboxNotificationKind;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.ToString;

import java.time.LocalDateTime;

@Entity
@Table(
    name = "inbox_notifications",
    indexes = {
        @Index(name = "idx_inbox_recipient_read_created", columnList = "recipient_id, is_read, created_at")
    }
)
@Data
@NoArgsConstructor
@AllArgsConstructor
public class InboxNotification {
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
    private InboxNotificationKind kind;

    @Column(nullable = false, length = 500)
    private String message;

    @Column(nullable = false)
    private Long threadId;

    @Column(length = 255)
    private String threadTitle;

    private Long commentId;

    @Column(name = "is_read", nullable = false)
    private Boolean read = false;

    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt = LocalDateTime.now();
}
