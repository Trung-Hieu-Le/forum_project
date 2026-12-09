package com.forum.user;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface UserRepository extends JpaRepository<User, Long> {
    Optional<User> findByUsername(String username);
    Optional<User> findByEmail(String email);
    Optional<User> findByResetToken(String resetToken);
    Optional<User> findByEmailVerificationToken(String emailVerificationToken);
    Optional<User> findByGoogleId(String googleId);
    boolean existsByUsername(String username);
    boolean existsByEmail(String email);
    boolean existsByUsernameAndIdNot(String username, Long id);
    boolean existsByEmailAndIdNot(String email, Long id);

    long countByRole(UserRole role);

    Optional<User> findFirstByRoleAndDeletedAtIsNullOrderByIdAsc(UserRole role);

    @Query("""
        SELECT u FROM User u
        WHERE u.deletedAt IS NULL
          AND (:role IS NULL OR u.role = :role)
          AND (
            :keyword IS NULL OR :keyword = ''
            OR LOWER(u.username) LIKE LOWER(CONCAT('%', :keyword, '%'))
            OR LOWER(u.email) LIKE LOWER(CONCAT('%', :keyword, '%'))
            OR LOWER(u.fullname) LIKE LOWER(CONCAT('%', :keyword, '%'))
          )
        """)
    Page<User> searchUsers(
        @Param("role") UserRole role,
        @Param("keyword") String keyword,
        Pageable pageable
    );
}
