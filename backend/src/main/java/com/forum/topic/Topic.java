package com.forum.topic;

import jakarta.persistence.*;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Entity
@Table(name = "topics")
@Getter
@Setter
@NoArgsConstructor
public class Topic {
    public static final int NAME_MAX = 100;
    public static final int DESCRIPTION_MAX = 500;
    public static final int ICON_MAX = 50;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Version
    private Long version;

    @Size(max = NAME_MAX)
    @Column(nullable = false, unique = true, length = NAME_MAX)
    private String name;

    @Size(max = DESCRIPTION_MAX)
    @Column(columnDefinition = "TEXT")
    private String description;

    @Size(max = ICON_MAX)
    @Column(length = ICON_MAX)
    private String icon;

    @Column(nullable = false)
    private Integer threadCount = 0;

    @Column(nullable = false)
    private Integer commentCount = 0;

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
        return this == other || (other instanceof Topic that && id != null && id.equals(that.getId()));
    }

    @Override
    public int hashCode() {
        return Topic.class.hashCode();
    }
}
