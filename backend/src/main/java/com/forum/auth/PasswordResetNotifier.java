package com.forum.auth;

interface PasswordResetNotifier {
    void sendResetLink(String email, String rawToken);
}
