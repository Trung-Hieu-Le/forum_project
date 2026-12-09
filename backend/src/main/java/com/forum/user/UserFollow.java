package com.forum.user;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;

/** A user follows another user. Rows are written with an idempotent SQL insert, see {@link UserFollowRepository}. */
@Entity
@Table(name = "user_follows")
@IdClass(UserFollowId.class)
@Getter
@NoArgsConstructor
public class UserFollow {

    @Id
    private Long followerId;

    @Id
    private Long followedId;

    @Column(nullable = false, insertable = false, updatable = false)
    private Instant createdAt;
}
