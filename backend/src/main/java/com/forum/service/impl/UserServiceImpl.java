package com.forum.service.impl;

import com.forum.dto.request.ChangePasswordRequest;
import com.forum.dto.request.LoginRequest;
import com.forum.dto.request.RegisterRequest;
import com.forum.dto.request.UpdateUserProfileRequest;
import com.forum.dto.response.AuthResponse;
import com.forum.dto.response.UserResponse;
import com.forum.entity.User;
import com.forum.enums.UserRole;
import com.forum.exception.AuthException;
import com.forum.exception.DuplicateResourceException;
import com.forum.exception.InvalidTokenException;
import com.forum.exception.UserNotFoundException;
import com.forum.exception.ValidationException;
import com.forum.repository.UserRepository;
import com.forum.security.CustomUserDetails;
import com.forum.security.JwtUtil;
import com.forum.service.PasswordResetNotifier;
import com.forum.service.UserService;
import com.forum.service.mapper.UserMapper;
import com.forum.util.TokenHashUtil;
import com.forum.util.UrlValidator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

@Service
public class UserServiceImpl implements UserService {
    private static final Logger log = LoggerFactory.getLogger(UserServiceImpl.class);

    private final AuthenticationManager authenticationManager;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtUtil jwtUtil;
    private final UserMapper userMapper;
    private final PasswordResetNotifier passwordResetNotifier;

    public UserServiceImpl(AuthenticationManager authenticationManager,
                          UserRepository userRepository,
                          PasswordEncoder passwordEncoder,
                          JwtUtil jwtUtil,
                          UserMapper userMapper,
                          PasswordResetNotifier passwordResetNotifier) {
        this.authenticationManager = authenticationManager;
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtUtil = jwtUtil;
        this.userMapper = userMapper;
        this.passwordResetNotifier = passwordResetNotifier;
    }

    @Override
    @Transactional(readOnly = true)
    public AuthResponse authenticate(LoginRequest loginRequest) {
        try {
            Authentication auth = authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(
                            loginRequest.getUsername(),
                            loginRequest.getPassword()));

            CustomUserDetails userDetails = (CustomUserDetails) auth.getPrincipal();
            User user = userRepository.findById(userDetails.getId())
                    .orElseThrow(() -> new UserNotFoundException("auth.userNotFound"));

            String token = jwtUtil.generateToken(user.getId(), user.getTokenVersion());

            return new AuthResponse(token, userMapper.toPrivateResponse(user));
        } catch (BadCredentialsException e) {
            throw new AuthException("auth.invalid");
        } catch (AuthenticationException e) {
            throw new AuthException("auth.failed");
        }
    }

    @Override
    @Transactional
    public void registerUser(RegisterRequest registerRequest) {
        if (!registerRequest.getPassword().equals(registerRequest.getConfirmPassword())) {
            throw new ValidationException("register.passwordsNotMatch");
        }
        if (userRepository.existsByUsername(registerRequest.getUsername())) {
            throw new DuplicateResourceException("register.username.exists");
        }
        if (userRepository.existsByEmail(registerRequest.getEmail())) {
            throw new DuplicateResourceException("register.email.exists");
        }

        User user = new User(
                registerRequest.getUsername(),
                registerRequest.getEmail(),
                passwordEncoder.encode(registerRequest.getPassword()),
                UserRole.USER);
        user.setFullname(registerRequest.getFullname());
        user.setPhone(registerRequest.getPhone());
        user.setTokenVersion(0L);
        userRepository.save(user);
    }

    @Override
    @Transactional
    public void initiatePasswordReset(String email) {
        Optional<User> userOpt = userRepository.findByEmail(email);
        if (userOpt.isEmpty()) {
            log.debug("Password reset requested for unknown email");
            return;
        }

        User user = userOpt.get();
        String rawToken = UUID.randomUUID().toString();
        user.setResetToken(TokenHashUtil.sha256(rawToken));
        user.setResetTokenExpiration(LocalDateTime.now().plusHours(1));
        userRepository.save(user);

        passwordResetNotifier.sendResetLink(email, rawToken);
        log.info("Password reset initiated for user id={}", user.getId());
    }

    @Override
    @Transactional
    public void resetPassword(String token, String newPassword, String confirmPassword) {
        if (!newPassword.equals(confirmPassword)) {
            throw new ValidationException("resetPassword.passwordsNotMatch");
        }

        String tokenHash = TokenHashUtil.sha256(token);
        User user = userRepository.findByResetToken(tokenHash)
                .orElseThrow(() -> new InvalidTokenException("resetPassword.invalidToken"));

        if (user.getResetTokenExpiration() == null || user.getResetTokenExpiration().isBefore(LocalDateTime.now())) {
            throw new InvalidTokenException("resetPassword.tokenExpired");
        }

        user.setPassword(passwordEncoder.encode(newPassword));
        user.setResetToken(null);
        user.setResetTokenExpiration(null);
        user.setTokenVersion(user.getTokenVersion() + 1);
        userRepository.save(user);
    }

    @Override
    @Transactional
    public void changePassword(ChangePasswordRequest changePasswordRequest) {
        User currentUser = getCurrentUserEntity();

        if (!passwordEncoder.matches(changePasswordRequest.getCurrentPassword(), currentUser.getPassword())) {
            throw new AuthException("changePassword.currentPassword.invalid");
        }

        if (!changePasswordRequest.getNewPassword().equals(changePasswordRequest.getConfirmPassword())) {
            throw new ValidationException("changePassword.passwordsNotMatch");
        }

        currentUser.setPassword(passwordEncoder.encode(changePasswordRequest.getNewPassword()));
        currentUser.setTokenVersion(currentUser.getTokenVersion() + 1);
        userRepository.save(currentUser);
    }

    @Override
    @Transactional(readOnly = true)
    public UserResponse getCurrentUser() {
        User user = getCurrentUserEntity();
        return userMapper.toPrivateResponse(user);
    }

    @Override
    @Transactional(readOnly = true)
    public User getCurrentUserEntity() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            throw new AuthException("auth.notAuthenticated");
        }

        CustomUserDetails userDetails = (CustomUserDetails) authentication.getPrincipal();
        return userRepository.findById(userDetails.getId())
                .orElseThrow(() -> new UserNotFoundException("user.notFound"));
    }

    @Override
    @Transactional
    public String refreshToken(String token) {
        Long userId = jwtUtil.extractUserIdForRefresh(token);
        Long tokenVersion = jwtUtil.extractTokenVersionForRefresh(token);

        User user = userRepository.findById(userId)
                .orElseThrow(() -> new UserNotFoundException("user.notFound"));

        if (!user.getTokenVersion().equals(tokenVersion)) {
            throw new InvalidTokenException("refreshToken.invalid");
        }

        user.setTokenVersion(user.getTokenVersion() + 1);
        userRepository.save(user);

        return jwtUtil.generateToken(userId, user.getTokenVersion());
    }

    @Override
    @Transactional
    public void invalidateSessions() {
        User user = getCurrentUserEntity();
        user.setTokenVersion(user.getTokenVersion() + 1);
        userRepository.save(user);
    }

    @Override
    @Transactional
    public UserResponse updateProfile(UpdateUserProfileRequest request) {
        User user = getCurrentUserEntity();

        if (request.getFullname() != null) {
            user.setFullname(request.getFullname());
        }

        if (request.getPhone() != null) {
            user.setPhone(request.getPhone());
        }

        if (request.getAvatar() != null) {
            UrlValidator.validateAvatarUrl(request.getAvatar());
            user.setAvatar(request.getAvatar().trim());
        }

        userRepository.save(user);
        return userMapper.toPrivateResponse(user);
    }
}
