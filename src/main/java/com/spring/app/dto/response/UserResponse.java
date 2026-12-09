package com.spring.app.dto.response;

import com.spring.app.enums.Role;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/**
 * Public projection of an account. Build it with {@link com.spring.app.mapper.UserMapper}, never by
 * exposing the entity.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Schema(description = "User profile")
public class UserResponse {

    private Long id;
    private String email;
    private String username;
    private Role role;
    private boolean enabled;
    private Instant lastLoginAt;
    private Instant createdAt;
}
