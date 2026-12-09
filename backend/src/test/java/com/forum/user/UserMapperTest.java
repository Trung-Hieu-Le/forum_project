package com.forum.user;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class UserMapperTest {

    private final UserMapper mapper = new UserMapper();

    @Test
    void publicResponseExposesRoleButNoPrivateFields() {
        User admin = new User("root", "root@example.com", "hash", UserRole.ADMIN);
        admin.setId(1L);

        UserResponse response = mapper.toPublicResponse(admin);

        assertThat(response.role()).isEqualTo(UserRole.ADMIN);
        assertThat(response.email()).isNull();
        assertThat(response.phone()).isNull();
    }
}
