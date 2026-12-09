package com.forum.auth;

/** A Google identity already verified by Spring Security's OIDC login. */
public record GoogleProfile(String subject, String email, boolean emailVerified, String name) {}
