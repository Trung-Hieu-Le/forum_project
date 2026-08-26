package com.forum.repository;

import com.forum.entity.Topic;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface TopicRepository extends JpaRepository<Topic, Long> {
    Optional<Topic> findByName(String name);
    List<Topic> findAllByOrderByNameAsc();

    @Modifying
    @Query("UPDATE Topic t SET t.threadCount = t.threadCount + 1 WHERE t.id = :id")
    void incrementThreadCount(@Param("id") Long id);

    @Modifying
    @Query("UPDATE Topic t SET t.threadCount = GREATEST(t.threadCount - 1, 0) WHERE t.id = :id")
    void decrementThreadCount(@Param("id") Long id);

    @Modifying
    @Query("UPDATE Topic t SET t.commentCount = t.commentCount + 1 WHERE t.id = :id")
    void incrementCommentCount(@Param("id") Long id);

    @Modifying
    @Query("UPDATE Topic t SET t.commentCount = GREATEST(t.commentCount - 1, 0) WHERE t.id = :id")
    void decrementCommentCount(@Param("id") Long id);
}
