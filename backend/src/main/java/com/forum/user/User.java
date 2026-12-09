package com.forum.user;

import com.fasterxml.jackson.annotation.JsonIgnore;

import jakarta.persistence.*;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Entity
@Table(name = "users")
@Getter
@Setter
@NoArgsConstructor
public class User {
    // Value rules live here, next to the columns they describe; DTOs, services and the frontend config reuse them.
    public static final int USERNAME_MIN = 3;
    public static final int USERNAME_MAX = 30;
    public static final int FULLNAME_MIN = 2;
    public static final int FULLNAME_MAX = 100;
    public static final int PASSWORD_MIN = 8;
    public static final int PASSWORD_MAX = 128;
    // Sign-in accepts passwords set before PASSWORD_MIN was raised (and the 7-character dev demo account).
    public static final int LOGIN_PASSWORD_MIN = 6;
    public static final int RESET_TOKEN_MAX = 255;
    public static final String PHONE_REGEX = "^[+]?[0-9]{7,15}$|^$";
    public static final int AVATAR_URL_MAX = 255;
    public static final int EMAIL_MAX = 255;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    
    @Size(max = FULLNAME_MAX)
    @Column(nullable = false, length = FULLNAME_MAX)
    private String fullname;
    
    @Size(max = USERNAME_MAX)
    @Column(nullable = false, unique = true, length = USERNAME_MAX)
    private String username;
    
    @Size(max = EMAIL_MAX)
    @Column(nullable = false, unique = true, length = EMAIL_MAX)
    private String email;

    @JsonIgnore
    @Column(nullable = false)
    private String password;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private UserRole role = UserRole.USER;

    @JsonIgnore
    @Size(max = RESET_TOKEN_MAX)
    @Column(length = RESET_TOKEN_MAX)
    private String resetToken;

    @JsonIgnore
    private Instant resetTokenExpiration;

    @Column(nullable = false)
    private Long tokenVersion = 0L;

    @Column(nullable = false)
    private Boolean enabled = true;

    /** Set when an admin deleted the account; the row stays as an anonymous tombstone. */
    private Instant deletedAt;

    @Column(nullable = false, updatable = false, insertable = false)
    private Instant createdAt;

    /** Who disabled the account: an admin, or the user themself for a self-disable. Null while enabled. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "disabled_by")
    private User disabledBy;

    private Instant disabledAt;

    /** When the user last asked to be re-enabled; null when no request is pending. */
    private Instant enableRequestedAt;

    /** An admin deleted the account: the row is an anonymised tombstone and can never sign in. */
    public boolean isDeleted() {
        return deletedAt != null;
    }

    /** The user disabled their own account (so they may enable it again themself). */
    public boolean isSelfDisabled() {
        return Boolean.FALSE.equals(enabled) && disabledBy != null && disabledBy.getId().equals(id);
    }

    // Existing rows default to verified; registerUser() sets false for new local sign-ups.
    @Column(nullable = false, columnDefinition = "BOOLEAN NOT NULL DEFAULT TRUE")
    private Boolean emailVerified = true;

    @JsonIgnore
    private String emailVerificationToken;

    @JsonIgnore
    private Instant emailVerificationExpiration;

    @JsonIgnore
    @Column(unique = true)
    private String googleId;

    @Size(max = AVATAR_URL_MAX)
    @Column(length = AVATAR_URL_MAX)
    private String avatar;
    private String phone;

    @Column(length = 5, nullable = false, columnDefinition = "VARCHAR(5) NOT NULL DEFAULT 'en'")
    private String preferredLanguage = "en";

    public User(String username, String email, String password, UserRole role) {
        this.username = username;
        this.email = email;
        this.password = password;
        this.role = role;
    }

    /** Identity equality: two instances are the same row when they share a non-null id. */
    @Override
    public boolean equals(Object other) {
        return this == other || (other instanceof User that && id != null && id.equals(that.getId()));
    }

    @Override
    public int hashCode() {
        return User.class.hashCode();
    }
}
