package com.forum.auth;

import com.forum.user.UserResponse;

/** Result of a login/refresh. The refresh token travels in an HttpOnly cookie, never in the JSON body. */
public record AuthSession(String accessToken, String refreshToken, UserResponse user) {}
