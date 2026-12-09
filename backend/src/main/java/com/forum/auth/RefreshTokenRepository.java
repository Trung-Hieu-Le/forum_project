package com.forum.auth;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;

public interface RefreshTokenRepository extends JpaRepository<RefreshToken, Long> {

    /** Locked so two concurrent refreshes with the same token are serialised, not both accepted. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from RefreshToken t where t.tokenHash = :hash")
    Optional<RefreshToken> findForUpdateByTokenHash(@Param("hash") String hash);

    Optional<RefreshToken> findFirstByFamilyIdOrderByCreatedAtDesc(String familyId);

    @Modifying
    @Query("update RefreshToken t set t.status = :status where t.familyId = :familyId and t.status <> :status")
    int updateStatusByFamilyId(@Param("familyId") String familyId, @Param("status") RefreshTokenStatus status);

    @Modifying
    @Query("update RefreshToken t set t.status = :status where t.userId = :userId and t.status <> :status")
    int updateStatusByUserId(@Param("userId") Long userId, @Param("status") RefreshTokenStatus status);

    @Modifying
    @Query("delete from RefreshToken t where t.expiresAt < :cutoff")
    int deleteExpiredBefore(@Param("cutoff") Instant cutoff);
}
