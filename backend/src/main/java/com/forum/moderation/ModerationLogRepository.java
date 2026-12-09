package com.forum.moderation;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface ModerationLogRepository extends JpaRepository<ModerationLog, Long> {

    @EntityGraph(attributePaths = {"actor"})
    Page<ModerationLog> findByTargetType(ModerationTargetType targetType, Pageable pageable);

    @EntityGraph(attributePaths = {"actor"})
    Page<ModerationLog> findByActor_Id(Long actorId, Pageable pageable);

    @EntityGraph(attributePaths = {"actor"})
    Page<ModerationLog> findAllByOrderByCreatedAtDesc(Pageable pageable);
}
