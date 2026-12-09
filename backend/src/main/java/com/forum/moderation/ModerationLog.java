package com.forum.moderation;

import com.forum.user.User;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Entity
@Table(name = "moderation_logs")
@Getter
@Setter
@NoArgsConstructor
public class ModerationLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "actor_id", nullable = false)
    private User actor;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private ModerationAction action;

    @Enumerated(EnumType.STRING)
    @Column(name = "target_type", nullable = false, length = 16)
    private ModerationTargetType targetType;

    @Column(name = "target_id", nullable = false)
    private Long targetId;

    @Column(length = 500)
    private String reason;

    @Column(nullable = false)
    private Instant createdAt = Instant.now();

    /** Identity equality: two instances are the same row when they share a non-null id. */
    @Override
    public boolean equals(Object other) {
        return this == other || (other instanceof ModerationLog that && id != null && id.equals(that.getId()));
    }

    @Override
    public int hashCode() {
        return ModerationLog.class.hashCode();
    }
}
