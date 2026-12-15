package com.spring.app.service;

import com.spring.app.entity.User;
import com.spring.app.enums.Role;
import com.spring.app.exception.ApiException;
import com.spring.app.exception.ErrorCode;
import com.spring.app.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Unit tests for {@link LoginAttemptService}: the failed-login counter and the lockout. */
@ExtendWith(MockitoExtension.class)
class LoginAttemptServiceTest {

    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private LoginAttemptService loginAttemptService;

    private User user;

    @BeforeEach
    void setUp() {
        user = User.builder()
                .email("jane@example.com").username("jane").password("$2a$hash")
                .role(Role.USER).enabled(true).locked(false).failedLoginCount(0)
                .build();
        user.setId(1L);
    }

    @Test
    void failureIncrementsTheCounterWithoutLockingBelowTheLimit() {
        when(userRepository.findByEmail("jane@example.com")).thenReturn(Optional.of(user));

        boolean locked = loginAttemptService.recordFailure("jane@example.com");

        assertThat(locked).isFalse();
        assertThat(user.getFailedLoginCount()).isEqualTo(1);
        verify(userRepository).save(user);
    }

    @Test
    void theFifthConsecutiveFailureLocksTheAccount() {
        user.setFailedLoginCount(User.MAX_FAILED_LOGINS - 1);
        when(userRepository.findByEmail("jane@example.com")).thenReturn(Optional.of(user));

        boolean locked = loginAttemptService.recordFailure("jane@example.com");

        assertThat(locked).isTrue();
        assertThat(user.isLocked()).isTrue();
        assertThat(user.getFailedLoginCount()).isEqualTo(User.MAX_FAILED_LOGINS);
    }

    @Test
    void failureForAnUnknownEmailChangesNothing() {
        when(userRepository.findByEmail("ghost@example.com")).thenReturn(Optional.empty());

        assertThat(loginAttemptService.recordFailure("ghost@example.com")).isFalse();
        verify(userRepository, never()).save(any());
    }

    @Test
    void successResetsTheCounterAndStampsLastLogin() {
        user.setFailedLoginCount(3);
        when(userRepository.findById(1L)).thenReturn(Optional.of(user));
        when(userRepository.save(user)).thenReturn(user);

        User result = loginAttemptService.recordSuccess(1L);

        assertThat(result.getFailedLoginCount()).isZero();
        assertThat(result.getLastLoginAt()).isNotNull();
    }

    @Test
    void successForAMissingAccountIsU001() {
        when(userRepository.findById(9L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> loginAttemptService.recordSuccess(9L))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getErrorCode())
                .isEqualTo(ErrorCode.USER_NOT_FOUND);
    }
}
