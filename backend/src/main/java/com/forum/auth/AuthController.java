package com.forum.auth;

import com.forum.shared.config.AppProperties;
import com.forum.shared.error.AuthException;
import com.forum.shared.error.InvalidTokenException;
import com.forum.shared.error.ProblemWriter;
import com.forum.shared.i18n.MessageUtil;
import com.forum.shared.web.ApiResponse;
import com.forum.user.UpdateUserProfileRequest;
import com.forum.user.UserResponse;
import com.forum.user.UserService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/auth")
class AuthController {
    
    private final AuthService authService;
    private final UserService userService;
    private final MessageUtil messageUtil;
    private final EmailVerificationService emailVerificationService;
    private final boolean googleEnabled;
    private final SessionService sessionService;
    private final RefreshCookie refreshCookie;
    private final OriginGuard originGuard;
    private final ProblemWriter problems;

    public AuthController(AuthService authService, UserService userService, MessageUtil messageUtil,
                          EmailVerificationService emailVerificationService,
                          AppProperties appProperties,
                          SessionService sessionService,
                          RefreshCookie refreshCookie,
                          OriginGuard originGuard,
                          ProblemWriter problems) {
        this.problems = problems;
        this.sessionService = sessionService;
        this.refreshCookie = refreshCookie;
        this.originGuard = originGuard;
        this.authService = authService;
        this.userService = userService;
        this.messageUtil = messageUtil;
        this.emailVerificationService = emailVerificationService;
        this.googleEnabled = appProperties.google().configured();
    }

    @GetMapping("/config")
    public ResponseEntity<ApiResponse> publicConfig() {
        Map<String, Object> data = new HashMap<>();
        data.put("googleEnabled", googleEnabled);
        data.put("emailVerificationRequired", emailVerificationService.isVerificationRequired());
        return ResponseEntity.ok(ApiResponse.success("Success", data));
    }

    @PostMapping("/verify-email")
    public ResponseEntity<ApiResponse> verifyEmail(@Valid @RequestBody VerifyEmailRequest request) {
        emailVerificationService.verify(request.token());
        return ResponseEntity.ok(ApiResponse.success(
            messageUtil.getMessage("verifyEmail.success", null)
        ));
    }

    @PostMapping("/resend-verification")
    public ResponseEntity<ApiResponse> resendVerification(@Valid @RequestBody ResendVerificationRequest request) {
        emailVerificationService.resend(request.email());
        return ResponseEntity.ok(ApiResponse.success(
            messageUtil.getMessage("resendVerification.success", null)
        ));
    }

    @PostMapping("/login")
    public ResponseEntity<ApiResponse> login(@Valid @RequestBody LoginRequest loginRequest) {
        return sessionResponse(authService.authenticate(loginRequest), "login.success");
    }

    @PostMapping("/register")
    public ResponseEntity<ApiResponse> register(@Valid @RequestBody RegisterRequest registerRequest) {
        authService.registerUser(registerRequest);
        return ResponseEntity.ok(ApiResponse.success(
            messageUtil.getMessage(
                emailVerificationService.isVerificationRequired() ? "register.successVerify" : "register.success", null)
        ));
    }

    @PostMapping("/forgot-password")
    public ResponseEntity<ApiResponse> forgotPassword(@Valid @RequestBody ForgotPasswordRequest request) {
        authService.initiatePasswordReset(request.email());
        return ResponseEntity.ok(ApiResponse.success(
            messageUtil.getMessage("forgotPassword.success", null)
        ));
    }

    @PostMapping("/reset-password")
    public ResponseEntity<ApiResponse> resetPassword(@Valid @RequestBody ResetPasswordRequest request) {
        authService.resetPassword(request.token(), request.newPassword(), request.confirmPassword());
        return ResponseEntity.ok(ApiResponse.success(
            messageUtil.getMessage("resetPassword.success", null)
        ));
    }

    @PostMapping("/change-password")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse> changePassword(@Valid @RequestBody ChangePasswordRequest request) {
        authService.changePassword(request);
        return ResponseEntity.ok(ApiResponse.success(
            messageUtil.getMessage("changePassword.success", null)
        ));
    }

    @GetMapping("/me")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse> getCurrentUser() {
        UserResponse user = userService.getCurrentUser();
        Map<String, Object> data = new HashMap<>();
        data.put("user", user);
        return ResponseEntity.ok(ApiResponse.success("Success", data));
    }

    /** Public: it must work with an expired access token. Only revokes the session named by the cookie. */
    @PostMapping("/logout")
    public ResponseEntity<ApiResponse> logout(HttpServletRequest request) {
        originGuard.check(request);
        refreshCookie.read(request).ifPresent(sessionService::end);
        return ResponseEntity.ok()
            .header(HttpHeaders.SET_COOKIE, refreshCookie.clear())
            .body(ApiResponse.success(messageUtil.getMessage("logout.success", null)));
    }

    /** Rotates the refresh cookie and returns a fresh access token. A bad token also clears the cookie. */
    @PostMapping("/refresh")
    public ResponseEntity<?> refresh(HttpServletRequest request) {
        originGuard.check(request);
        try {
            String token = refreshCookie.read(request)
                .orElseThrow(() -> new InvalidTokenException("refreshToken.invalid"));
            return sessionResponse(sessionService.refresh(token), "refreshToken.success");
        } catch (InvalidTokenException | AuthException e) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .header(HttpHeaders.SET_COOKIE, refreshCookie.clear())
                .body(problems.problem(HttpStatus.UNAUTHORIZED, problems.text(e.getMessage())));
        }
    }

    @PutMapping("/profile")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse> updateProfile(@Valid @RequestBody UpdateUserProfileRequest request) {
        UserResponse updatedUser = userService.updateProfile(request);
        Map<String, Object> data = new HashMap<>();
        data.put("user", updatedUser);
        return ResponseEntity.ok(ApiResponse.success(
            messageUtil.getMessage("profile.updateSuccess", null), data
        ));
    }

    private ResponseEntity<ApiResponse> sessionResponse(AuthSession session, String messageKey) {
        Map<String, Object> data = new HashMap<>();
        data.put("token", session.accessToken());
        data.put("user", session.user());
        return ResponseEntity.ok()
            .header(HttpHeaders.SET_COOKIE, refreshCookie.issue(session.refreshToken()))
            .body(ApiResponse.success(messageUtil.getMessage(messageKey, null), data));
    }
}
