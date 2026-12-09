package com.spring.app.dto.response;

import com.spring.app.enums.Role;

/** What {@code GET /api/v1/me} returns: the identity the access token proved. */
public record MeResponse(Long id, String email, String username, Role role) {
}
