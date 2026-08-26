package com.forum.service;

public interface PasswordResetNotifier {
    void sendResetLink(String email, String rawToken);
}
