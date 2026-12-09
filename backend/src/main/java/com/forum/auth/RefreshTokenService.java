package com.forum.auth;

import java.time.Duration;
import com.forum.shared.error.InvalidTokenException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.Optional;
import java.util.UUID;

/**
 * Opaque, rotating refresh tokens. Each exchange retires the presented token and issues a new one in the
 * same family. Presenting a retired token means it leaked (or a client raced), so the whole family is revoked.
 */
@Service
class RefreshTokenService {
    private static final Logger log = LoggerFactory.getLogger(RefreshTokenService.class);
    private static final String INVALID = "refreshToken.invalid";

    public record Issued(Long userId, String token) {}

    private final RefreshTokenRepository repository;
    private final long lifetimeMs;
    /** A just-rotated token is still accepted for this long, so concurrent refreshes do not look like token theft. */
    private static final Duration REUSE_GRACE = Duration.ofSeconds(10);

    private final SecureRandom random = new SecureRandom();

    public RefreshTokenService(RefreshTokenRepository repository, JwtProperties properties) {
        this.repository = repository;
        this.lifetimeMs = properties.refreshExpirationMs();
    }

    /** Starts a new family (a login). */
    @Transactional
    public Issued issue(Long userId) {
        return store(userId, UUID.randomUUID().toString());
    }

    /**
     * Exchanges a valid token for the next one in its family. Reuse of a retired token revokes the family;
     * that revocation must survive the exception, hence {@code noRollbackFor}.
     */
    @Transactional(noRollbackFor = InvalidTokenException.class)
    public Issued rotate(String rawToken) {
        RefreshToken current = repository.findForUpdateByTokenHash(TokenHashUtil.sha256(rawToken))
            .orElseThrow(() -> new InvalidTokenException(INVALID));
        if (current.getStatus() == RefreshTokenStatus.ROTATED && rotatedJustNow(current)) {
            // Two tabs (or a reload plus a background refresh) sent the same cookie at once. Not a theft: let
            // this caller continue the family instead of signing everybody out.
            return store(current.getUserId(), current.getFamilyId());
        }
        if (current.getStatus() != RefreshTokenStatus.ACTIVE) {
            repository.updateStatusByFamilyId(current.getFamilyId(), RefreshTokenStatus.REVOKED);
            log.warn("Refresh token reuse detected for user id={}; family revoked", current.getUserId());
            throw new InvalidTokenException(INVALID);
        }
        if (current.getExpiresAt().isBefore(Instant.now())) {
            throw new InvalidTokenException(INVALID);
        }
        current.setStatus(RefreshTokenStatus.ROTATED);
        return store(current.getUserId(), current.getFamilyId());
    }

    /**
     * Logout of one session. Unknown tokens are ignored so logout is always idempotent.
     *
     * @return the owner of the revoked session, empty for an unknown token
     */
    @Transactional
    public Optional<Long> revokeFamily(String rawToken) {
        return repository.findForUpdateByTokenHash(TokenHashUtil.sha256(rawToken)).map(t -> {
            repository.updateStatusByFamilyId(t.getFamilyId(), RefreshTokenStatus.REVOKED);
            return t.getUserId();
        });
    }

    /** Password change, password reset, ban: every session of the user ends. */
    @Transactional
    public void revokeAll(Long userId) {
        repository.updateStatusByUserId(userId, RefreshTokenStatus.REVOKED);
    }

    @Scheduled(cron = "0 17 3 * * *")
    @Transactional
    public void purgeExpired() {
        int removed = repository.deleteExpiredBefore(Instant.now().minus(Duration.ofDays(1)));
        log.info("Purged {} expired refresh tokens", removed);
    }

    /** True when the family's newest token was issued within {@link #REUSE_GRACE}, i.e. this token was just rotated. */
    private boolean rotatedJustNow(RefreshToken rotated) {
        return repository.findFirstByFamilyIdOrderByCreatedAtDesc(rotated.getFamilyId())
            .map(newest -> newest.getCreatedAt().isAfter(Instant.now().minus(REUSE_GRACE)))
            .orElse(false);
    }

    private Issued store(Long userId, String familyId) {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String raw = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        repository.save(new RefreshToken(userId, TokenHashUtil.sha256(raw), familyId,
            Instant.now().plusNanos(lifetimeMs * 1_000_000)));
        return new Issued(userId, raw);
    }
}
