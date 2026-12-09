package com.forum.thread;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;

/** A user follows a thread. Rows are written with an idempotent SQL insert, see {@link ThreadFollowRepository}. */
@Entity
@Table(name = "thread_follows")
@IdClass(ThreadFollowId.class)
@Getter
@NoArgsConstructor
public class ThreadFollow {

    @Id
    private Long followerId;

    @Id
    private Long threadId;

    @Column(nullable = false, insertable = false, updatable = false)
    private Instant createdAt;
}
