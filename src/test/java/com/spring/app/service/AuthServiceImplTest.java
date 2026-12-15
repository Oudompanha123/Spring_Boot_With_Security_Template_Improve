package com.spring.app.service;

import com.spring.app.dto.request.LoginRequest;
import com.spring.app.dto.request.SignupRequest;
import com.spring.app.dto.response.AuthResponse;
import com.spring.app.dto.response.UserResponse;
import com.spring.app.entity.User;
import com.spring.app.enums.Role;
import com.spring.app.exception.ApiException;
import com.spring.app.exception.ErrorCode;
import com.spring.app.messaging.event.UserRegisteredEvent;
import com.spring.app.repository.UserRepository;
import com.spring.app.security.CustomUserDetails;
import com.spring.app.security.JwtTokenProvider;
import com.spring.app.service.RefreshTokenStore.StoredRefreshToken;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.MalformedJwtException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Unit tests for {@link AuthServiceImpl}. Every collaborator — authentication manager, repositories,
 * token provider, token store, password encoder, event publisher — is a Mockito mock, so each test
 * pins down one branch of the service's own logic.
 */
@ExtendWith(MockitoExtension.class)
class AuthServiceImplTest {

    @Mock private AuthenticationManager authenticationManager;
    @Mock private LoginAttemptService loginAttemptService;
    @Mock private UserRepository userRepository;
    @Mock private RefreshTokenStore refreshTokenStore;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private JwtTokenProvider tokenProvider;
    @Mock private ApplicationEventPublisher events;

    @InjectMocks
    private AuthServiceImpl authService;

    @Captor private ArgumentCaptor<User> userCaptor;
    @Captor private ArgumentCaptor<UserRegisteredEvent> eventCaptor;

    private User user;

    @BeforeEach
    void setUp() {
        user = User.builder()
                .email("jane@example.com")
                .username("jane")
                .password("$2a$hash")
                .role(Role.MANAGER)
                .enabled(true)
                .locked(false)
                .build();
        user.setId(42L);
    }

    /** Stubs what issueTokens() needs, and returns the refresh token it will issue. */
    private JwtTokenProvider.IssuedRefreshToken stubTokenIssue() {
        JwtTokenProvider.IssuedRefreshToken refresh = new JwtTokenProvider.IssuedRefreshToken(
                "refresh.jwt", "new-jti", Instant.now().plus(8, ChronoUnit.HOURS));
        when(tokenProvider.generateAccessToken(user)).thenReturn("access.jwt");
        when(tokenProvider.generateRefreshToken(user)).thenReturn(refresh);
        when(tokenProvider.getAccessTtlSeconds()).thenReturn(300L);
        return refresh;
    }

    private static void assertErrorCode(Throwable thrown, ErrorCode expected) {
        assertThat(thrown).isInstanceOf(ApiException.class);
        assertThat(((ApiException) thrown).getErrorCode()).isEqualTo(expected);
    }

    // =====================================================================

    @Nested
    @DisplayName("signup")
    class Signup {

        private SignupRequest request(String email) {
            SignupRequest request = new SignupRequest();
            request.setEmail(email);
            request.setUsername("  newuser  ");
            request.setPassword("Str0ngPassw0rd");
            return request;
        }

        @Test
        void createsAUserWithNormalisedEmailHashedPasswordAndRoleUser() {
            when(userRepository.existsByEmail("new@example.com")).thenReturn(false);
            when(passwordEncoder.encode("Str0ngPassw0rd")).thenReturn("$2a$encoded");
            when(userRepository.saveAndFlush(any(User.class))).thenAnswer(inv -> {
                User saved = inv.getArgument(0);
                saved.setId(5L);
                return saved;
            });

            UserResponse response = authService.signup(request("  New@Example.COM "));

            verify(userRepository).saveAndFlush(userCaptor.capture());
            User saved = userCaptor.getValue();
            assertThat(saved.getEmail()).isEqualTo("new@example.com");
            assertThat(saved.getUsername()).isEqualTo("newuser");
            assertThat(saved.getPassword()).isEqualTo("$2a$encoded");
            assertThat(saved.getRole()).isEqualTo(Role.USER);
            assertThat(saved.isEnabled()).isTrue();
            assertThat(saved.isLocked()).isFalse();

            assertThat(response.getId()).isEqualTo(5L);
            assertThat(response.getEmail()).isEqualTo("new@example.com");
        }

        @Test
        void publishesUserRegistered() {
            when(userRepository.existsByEmail(anyString())).thenReturn(false);
            when(passwordEncoder.encode(anyString())).thenReturn("$2a$encoded");
            when(userRepository.saveAndFlush(any(User.class))).thenAnswer(inv -> {
                User saved = inv.getArgument(0);
                saved.setId(5L);
                return saved;
            });

            authService.signup(request("new@example.com"));

            verify(events).publishEvent(eventCaptor.capture());
            assertThat(eventCaptor.getValue().userId()).isEqualTo(5L);
            assertThat(eventCaptor.getValue().email()).isEqualTo("new@example.com");
        }

        @Test
        void existingEmailIsU002AndNothingIsSaved() {
            when(userRepository.existsByEmail("jane@example.com")).thenReturn(true);

            Throwable thrown = catchThrowable(
                    () -> authService.signup(request("jane@example.com")));

            assertErrorCode(thrown, ErrorCode.EMAIL_ALREADY_EXISTS);
            verify(userRepository, never()).saveAndFlush(any());
            verifyNoInteractions(passwordEncoder, events);
        }

        @Test
        void losingTheUniqueEmailRaceIsAlsoU002() {
            when(userRepository.existsByEmail(anyString())).thenReturn(false);
            when(passwordEncoder.encode(anyString())).thenReturn("$2a$encoded");
            when(userRepository.saveAndFlush(any(User.class)))
                    .thenThrow(new DataIntegrityViolationException("duplicate key"));

            Throwable thrown = catchThrowable(
                    () -> authService.signup(request("race@example.com")));

            assertErrorCode(thrown, ErrorCode.EMAIL_ALREADY_EXISTS);
            verifyNoInteractions(events);
        }
    }

    // =====================================================================

    @Nested
    @DisplayName("login")
    class Login {

        private LoginRequest request(String email, String password) {
            LoginRequest request = new LoginRequest();
            request.setEmail(email);
            request.setPassword(password);
            return request;
        }

        @Test
        void successIssuesBothTokensAndRecordsOnlyTheRefreshTokenId() {
            CustomUserDetails principal = CustomUserDetails.from(user);
            when(authenticationManager.authenticate(any()))
                    .thenReturn(new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
            when(loginAttemptService.recordSuccess(42L)).thenReturn(user);
            JwtTokenProvider.IssuedRefreshToken refresh = stubTokenIssue();

            AuthResponse response = authService.login(request(" JANE@example.com ", "secret"));

            assertThat(response.getAccessToken()).isEqualTo("access.jwt");
            assertThat(response.getRefreshToken()).isEqualTo("refresh.jwt");
            assertThat(response.getTokenType()).isEqualTo("Bearer");
            assertThat(response.getExpiresIn()).isEqualTo(300L);
            assertThat(response.getSub()).isEqualTo("role_manager");
            assertThat(response.getScope()).isEqualTo("MANAGER");

            // Only the jti is stored, never the token itself.
            verify(refreshTokenStore).issue(42L, "new-jti", refresh.expiresAt());
        }

        @Test
        void emailIsNormalisedBeforeAuthenticating() {
            when(authenticationManager.authenticate(any())).thenThrow(new BadCredentialsException("bad"));

            assertThatThrownBy(() -> authService.login(request("  JANE@Example.com ", "wrong")))
                    .isInstanceOf(BadCredentialsException.class);

            verify(authenticationManager).authenticate(
                    new UsernamePasswordAuthenticationToken("jane@example.com", "wrong"));
        }

        @Test
        void wrongPasswordRecordsAFailureAndRethrows() {
            when(authenticationManager.authenticate(any())).thenThrow(new BadCredentialsException("bad"));
            when(loginAttemptService.recordFailure("jane@example.com")).thenReturn(false);

            assertThatThrownBy(() -> authService.login(request("jane@example.com", "wrong")))
                    .isInstanceOf(BadCredentialsException.class);

            verifyNoInteractions(tokenProvider, refreshTokenStore);
        }

        @Test
        void theFailureThatLocksTheAccountReportsLocked() {
            when(authenticationManager.authenticate(any())).thenThrow(new BadCredentialsException("bad"));
            when(loginAttemptService.recordFailure("jane@example.com")).thenReturn(true);

            assertThatThrownBy(() -> authService.login(request("jane@example.com", "wrong")))
                    .isInstanceOf(LockedException.class);
        }
    }

    // =====================================================================

    @Nested
    @DisplayName("refresh")
    class Refresh {

        private Claims claims;

        @BeforeEach
        void setUp() {
            claims = mock(Claims.class);
        }

        private void givenStoredToken(boolean revoked, Instant expiresAt) {
            when(tokenProvider.parseRefreshToken("refresh.jwt")).thenReturn(claims);
            when(claims.getId()).thenReturn("old-jti");
            when(refreshTokenStore.find("old-jti"))
                    .thenReturn(Optional.of(new StoredRefreshToken(42L, "old-jti", expiresAt, revoked)));
        }

        private Instant inOneHour() {
            return Instant.now().plus(1, ChronoUnit.HOURS);
        }

        @Test
        void rotatesTheTokenRevokingTheOldOneAndIssuingANewPair() {
            givenStoredToken(false, inOneHour());
            when(userRepository.findById(42L)).thenReturn(Optional.of(user));
            stubTokenIssue();

            AuthResponse response = authService.refresh("refresh.jwt");

            verify(refreshTokenStore).revoke("old-jti");
            verify(refreshTokenStore).issue(eq(42L),
                    eq("new-jti"), any(Instant.class));
            assertThat(response.getAccessToken()).isEqualTo("access.jwt");
            assertThat(response.getRefreshToken()).isEqualTo("refresh.jwt");
        }

        @Test
        void expiredJwtIsA009() {
            when(tokenProvider.parseRefreshToken("refresh.jwt"))
                    .thenThrow(new ExpiredJwtException(null, null, "expired"));

            assertErrorCode(catchThrowable(() -> authService.refresh("refresh.jwt")),
                    ErrorCode.REFRESH_TOKEN_EXPIRED);
            verifyNoInteractions(refreshTokenStore);
        }

        @Test
        void forgedOrMalformedJwtIsA008() {
            when(tokenProvider.parseRefreshToken("refresh.jwt")).thenThrow(new MalformedJwtException("bad"));

            assertErrorCode(catchThrowable(() -> authService.refresh("refresh.jwt")),
                    ErrorCode.REFRESH_TOKEN_INVALID);
            verifyNoInteractions(refreshTokenStore);
        }

        @Test
        void unknownTokenIdIsA008() {
            when(tokenProvider.parseRefreshToken("refresh.jwt")).thenReturn(claims);
            when(claims.getId()).thenReturn("old-jti");
            when(refreshTokenStore.find("old-jti")).thenReturn(Optional.empty());

            assertErrorCode(catchThrowable(() -> authService.refresh("refresh.jwt")),
                    ErrorCode.REFRESH_TOKEN_INVALID);
        }

        @Test
        void alreadyUsedTokenIsA008AndIssuesNothing() {
            givenStoredToken(true, inOneHour());

            assertErrorCode(catchThrowable(() -> authService.refresh("refresh.jwt")),
                    ErrorCode.REFRESH_TOKEN_INVALID);
            verify(refreshTokenStore, never()).revoke(anyString());
            verify(refreshTokenStore, never()).issue(any(), any(), any());
        }

        @Test
        void storedRecordPastItsExpiryIsA009() {
            givenStoredToken(false, Instant.now().minus(1, ChronoUnit.MINUTES));

            assertErrorCode(catchThrowable(() -> authService.refresh("refresh.jwt")),
                    ErrorCode.REFRESH_TOKEN_EXPIRED);
        }

        @Test
        void tokenWhoseAccountIsGoneIsA008() {
            givenStoredToken(false, inOneHour());
            when(userRepository.findById(42L)).thenReturn(Optional.empty());

            assertErrorCode(catchThrowable(() -> authService.refresh("refresh.jwt")),
                    ErrorCode.REFRESH_TOKEN_INVALID);
        }

        @Test
        void lockedAccountIsA006() {
            givenStoredToken(false, inOneHour());
            user.setLocked(true);
            when(userRepository.findById(42L)).thenReturn(Optional.of(user));

            assertErrorCode(catchThrowable(() -> authService.refresh("refresh.jwt")),
                    ErrorCode.ACCOUNT_LOCKED);
            verify(refreshTokenStore, never()).revoke(anyString());
        }

        @Test
        void disabledAccountIsA007() {
            givenStoredToken(false, inOneHour());
            user.setEnabled(false);
            when(userRepository.findById(42L)).thenReturn(Optional.of(user));

            assertErrorCode(catchThrowable(() -> authService.refresh("refresh.jwt")),
                    ErrorCode.ACCOUNT_DISABLED);
        }
    }

    // =====================================================================

    @Test
    @DisplayName("logout revokes every refresh token of the user")
    void logoutRevokesAllRefreshTokens() {
        when(refreshTokenStore.revokeAllFor(42L)).thenReturn(3);

        authService.logout(42L);

        verify(refreshTokenStore).revokeAllFor(42L);
    }
}
