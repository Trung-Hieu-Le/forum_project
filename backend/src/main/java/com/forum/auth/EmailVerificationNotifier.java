package com.forum.auth;

interface EmailVerificationNotifier {
    void sendVerificationLink(String email, String rawToken);
}
