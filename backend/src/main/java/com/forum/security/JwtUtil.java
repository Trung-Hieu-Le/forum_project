package com.forum.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;

@Component
public class JwtUtil {

    private static final String CLAIM_TOKEN_VERSION = "tv";

    @Value("${jwt.secret}")
    private String secret;

    @Value("${jwt.expiration-ms}")
    private Long expirationMs;

    @Value("${jwt.refresh-grace-ms:900000}")
    private Long refreshGraceMs;

    private SecretKey getSigningKey() {
        byte[] secretBytes = secret.getBytes(StandardCharsets.UTF_8);
        if (secretBytes.length < 32) {
            throw new IllegalArgumentException("JWT secret must be at least 32 characters (256 bits) for security");
        }
        return Keys.hmacShaKeyFor(secretBytes);
    }

    public String generateToken(Long userId, Long tokenVersion) {
        Date now = new Date();
        Date expiration = new Date(now.getTime() + expirationMs);

        return Jwts.builder()
                .subject(String.valueOf(userId))
                .claim(CLAIM_TOKEN_VERSION, tokenVersion != null ? tokenVersion : 0L)
                .issuedAt(now)
                .expiration(expiration)
                .signWith(getSigningKey())
                .compact();
    }

    public String generateToken(Long userId) {
        return generateToken(userId, 0L);
    }

    public Long getUserIdFromToken(String token) {
        return Long.parseLong(parseClaims(token).getSubject());
    }

    public Long extractUserId(String token) {
        return getUserIdFromToken(token);
    }

    public Long extractTokenVersion(String token) {
        Claims claims = parseClaims(token);
        return readTokenVersion(claims);
    }

    public boolean validateToken(String token) {
        try {
            Claims claims = parseClaims(token);
            Date expiration = claims.getExpiration();
            return expiration == null || !expiration.before(new Date());
        } catch (ExpiredJwtException e) {
            return false;
        } catch (Exception e) {
            return false;
        }
    }

    public Long extractUserIdForRefresh(String token) {
        Claims claims = parseClaimsAllowExpired(token);
        assertWithinRefreshGrace(claims);
        return Long.parseLong(claims.getSubject());
    }

    public Long extractTokenVersionForRefresh(String token) {
        Claims claims = parseClaimsAllowExpired(token);
        assertWithinRefreshGrace(claims);
        return readTokenVersion(claims);
    }

    public Long getExpiration() {
        return expirationMs;
    }

    private Claims parseClaims(String token) {
        return Jwts.parser()
                .verifyWith(getSigningKey())
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    private Claims parseClaimsAllowExpired(String token) {
        try {
            return parseClaims(token);
        } catch (ExpiredJwtException e) {
            return e.getClaims();
        }
    }

    private void assertWithinRefreshGrace(Claims claims) {
        Date expiration = claims.getExpiration();
        if (expiration == null) {
            return;
        }
        if (!expiration.before(new Date())) {
            return;
        }
        long elapsed = System.currentTimeMillis() - expiration.getTime();
        if (elapsed > refreshGraceMs) {
            throw new ExpiredJwtException(null, claims, "Token is outside refresh grace period");
        }
    }

    private Long readTokenVersion(Claims claims) {
        Object version = claims.get(CLAIM_TOKEN_VERSION);
        if (version instanceof Number number) {
            return number.longValue();
        }
        return 0L;
    }
}
