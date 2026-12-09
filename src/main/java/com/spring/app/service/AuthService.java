package com.spring.app.service;

import com.spring.app.dto.response.AuthResponse;
import com.spring.app.dto.request.LoginRequest;
import com.spring.app.dto.request.SignupRequest;
import com.spring.app.dto.response.UserResponse;

public interface AuthService {

    /** Creates a {@code USER} account. Never anything more privileged. */
    UserResponse signup(SignupRequest request);

    AuthResponse login(LoginRequest request);

    /** Exchanges a live refresh token for a new pair, rotating the refresh token. */
    AuthResponse refresh(String refreshToken);

    /** Revokes every refresh token the user holds, so no further refresh can succeed. */
    void logout(Long userId);
}
