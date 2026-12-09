package com.spring.app.mapper;

import com.spring.app.common.ApiResponse;
import com.spring.app.dto.response.AuthResponse;
import com.spring.app.dto.response.LoginResponse;
import com.spring.app.entity.User;

import java.util.Locale;

/** Builds the token responses returned by login and refresh. */
public final class AuthMapper {

    private AuthMapper() {
    }

    /**
     * Combines freshly issued tokens with the role of the {@code user} they were issued to.
     *
     * <p>No user object in the body: the caller already knows who it just authenticated as, the
     * access token carries the id, email and role for anything that needs them, and GET
     * /api/v1/me returns the profile on demand. Shipping it here as well means every login and
     * every refresh copies account data into logs, proxies and client storage for no use.
     */
    public static AuthResponse toAuthResponse(User user, String accessToken, String refreshToken,
                                              long expiresInSeconds) {
        return AuthResponse.builder()
                .accessToken(accessToken)
                .refreshToken(refreshToken)
                .tokenType("Bearer")
                .expiresIn(expiresInSeconds)
                // Both derived from the role, per the agreed login contract: `sub` is the Spring
                // authority lowercased (ROLE_MANAGER -> role_manager) and `scope` is the bare role
                // name (MANAGER). Neither identifies the account - the access token carries that.
                //
                // Locale.ROOT is not decoration: under a Turkish locale the default toLowerCase()
                // turns the I in ADMIN into a dotless i, so ROLE_ADMIN would become "role_admın"
                // and no client comparison would ever match it.
                .sub(user.getRole().authority().toLowerCase(Locale.ROOT))
                .scope(user.getRole().name())
                .build();
    }

    /** Wraps tokens in the {@code status}/{@code res} envelope that only the login endpoint uses. */
    public static LoginResponse toLoginResponse(AuthResponse tokens) {
        return new LoginResponse(
                new ApiResponse.Status(200, "Success"),
                new LoginResponse.Res(
                        new LoginResponse.TokenData(
                                tokens.getAccessToken(),
                                tokens.getRefreshToken(),
                                tokens.getTokenType(),
                                tokens.getExpiresIn()
                        ),
                        tokens.getSub(),
                        tokens.getScope()
                )
        );
    }
}
