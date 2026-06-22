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
import com.forum.service.UserService;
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
import java.util.UUID;

@Service
public class UserServiceImpl implements UserService {
    private final AuthenticationManager authenticationManager;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtUtil jwtUtil;

    public UserServiceImpl(AuthenticationManager authenticationManager, 
                          UserRepository userRepository,
                          PasswordEncoder passwordEncoder, 
                          JwtUtil jwtUtil) {
        this.authenticationManager = authenticationManager;
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtUtil = jwtUtil;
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
            
            String token = jwtUtil.generateToken(user.getId());
            
            UserResponse userResponse = mapToUserResponse(user);
            return new AuthResponse(token, userResponse);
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
        userRepository.save(user);
    }

    @Override
    @Transactional
    public String initiatePasswordReset(String email) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new UserNotFoundException("forgotPassword.emailNotFound"));
        String resetToken = UUID.randomUUID().toString();
        user.setResetToken(resetToken);
        user.setResetTokenExpiration(LocalDateTime.now().plusHours(1));
        userRepository.save(user);
        return resetToken;
    }

    @Override
    @Transactional
    public void resetPassword(String token, String newPassword, String confirmPassword) {
        if (!newPassword.equals(confirmPassword)) {
            throw new ValidationException("resetPassword.passwordsNotMatch");
        }
        User user = userRepository.findByResetToken(token)
                .orElseThrow(() -> new InvalidTokenException("resetPassword.invalidToken"));

        if (user.getResetTokenExpiration() == null || user.getResetTokenExpiration().isBefore(LocalDateTime.now())) {
            throw new InvalidTokenException("resetPassword.tokenExpired");
        }

        user.setPassword(passwordEncoder.encode(newPassword));
        user.setResetToken(null);
        user.setResetTokenExpiration(null);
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
        userRepository.save(currentUser);
    }

    @Override
    @Transactional(readOnly = true)
    public UserResponse getCurrentUser() {
        User user = getCurrentUserEntity();
        return mapToUserResponse(user);
    }

    @Override
    @Transactional(readOnly = true)
    public User getCurrentUserEntity() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            throw new AuthException("auth.notAuthenticated");
        }

        CustomUserDetails userDetails = (CustomUserDetails) authentication.getPrincipal();
        User user = userRepository.findById(userDetails.getId())
                .orElseThrow(() -> new UserNotFoundException("user.notFound"));

        // Verify user is still active
        if (user == null) {
            throw new UserNotFoundException("user.notFound");
        }
        return user;
    }

    @Override
    @Transactional(readOnly = true)
    public String refreshToken(String expiredToken) {
        if (!jwtUtil.validateToken(expiredToken)) {
            throw new InvalidTokenException("refreshToken.invalid");
        }

        Long userId = jwtUtil.extractUserId(expiredToken);
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new UserNotFoundException("user.notFound"));

        if (user == null) {
            throw new UserNotFoundException("user.notFound");
        }

        return jwtUtil.generateToken(userId);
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
            user.setAvatar(request.getAvatar());
        }

        userRepository.save(user);
        return mapToUserResponse(user);
    }

    private UserResponse mapToUserResponse(User user) {
        return new UserResponse(
                user.getId(),
                user.getUsername(),
                user.getEmail(),
                user.getFullname(),
                user.getPhone(),
                user.getAvatar(),
                user.getRole()
        );
    }
}
