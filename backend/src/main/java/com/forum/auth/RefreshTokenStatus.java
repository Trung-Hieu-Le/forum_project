package com.forum.auth;

public enum RefreshTokenStatus {
    ACTIVE,
    /** Already exchanged for a newer token; presenting it again signals theft. */
    ROTATED,
    REVOKED
}
