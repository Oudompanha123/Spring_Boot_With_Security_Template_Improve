package com.spring.app.mapper;

import com.spring.app.dto.response.UserResponse;
import com.spring.app.entity.User;

/**
 * Converts {@link User} to its public projection.
 *
 * <p>Built field by field from the entity on purpose. Returning the entity itself is how password
 * hashes, lock counters and audit columns end up in a JSON response the day someone adds a field.
 */
public final class UserMapper {

    private UserMapper() {
    }

    public static UserResponse toResponse(User user) {
        return UserResponse.builder()
                .id(user.getId())
                .email(user.getEmail())
                .username(user.getUsername())
                .role(user.getRole())
                .enabled(user.isEnabled())
                .lastLoginAt(user.getLastLoginAt())
                .createdAt(user.getCreatedAt())
                .build();
    }
}
