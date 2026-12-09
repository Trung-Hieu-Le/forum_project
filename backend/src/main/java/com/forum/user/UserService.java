package com.forum.user;

import com.forum.shared.error.UserNotFoundException;
import com.forum.shared.security.SecurityUtils;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** The signed-in user's own profile. Credentials and sessions live in the {@code auth} package. */
@Service
public class UserService {

    private final UserRepository userRepository;
    private final UserMapper userMapper;

    public UserService(UserRepository userRepository, UserMapper userMapper) {
        this.userRepository = userRepository;
        this.userMapper = userMapper;
    }

    @Transactional(readOnly = true)
    public UserResponse getCurrentUser() {
        return userMapper.toPrivateResponse(getCurrentUserEntity());
    }

    @Transactional(readOnly = true)
    public User getCurrentUserEntity() {
        return userRepository.findById(SecurityUtils.getCurrentUserId())
                .orElseThrow(() -> new UserNotFoundException("user.notFound"));
    }

    @CacheEvict(value = {"threadFeed", "threadDetail"}, allEntries = true)
    @Transactional
    public UserResponse updateProfile(UpdateUserProfileRequest request) {
        User user = getCurrentUserEntity();
        if (request.fullname() != null) {
            user.setFullname(request.fullname());
        }
        if (request.phone() != null) {
            user.setPhone(request.phone());
        }
        return userMapper.toPrivateResponse(userRepository.save(user));
    }
}
