package com.spring.app.security;

import com.spring.app.entity.User;
import com.spring.app.enums.Role;
import com.spring.app.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UsernameNotFoundException;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

/** Unit tests for {@link CustomUserDetailsService}: how login looks up an account. */
@ExtendWith(MockitoExtension.class)
class CustomUserDetailsServiceTest {

    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private CustomUserDetailsService service;

    private User user(boolean locked, boolean enabled) {
        User user = User.builder()
                .email("jane@example.com").username("jane").password("$2a$hash")
                .role(Role.ADMIN).enabled(enabled).locked(locked)
                .build();
        user.setId(3L);
        return user;
    }

    @Test
    void loadsByNormalisedEmailWithRoleAuthority() {
        when(userRepository.findByEmail("jane@example.com")).thenReturn(Optional.of(user(false, true)));

        UserDetails details = service.loadUserByUsername("  JANE@Example.com ");

        assertThat(details).isInstanceOf(CustomUserDetails.class);
        assertThat(((CustomUserDetails) details).getId()).isEqualTo(3L);
        assertThat(details.getPassword()).isEqualTo("$2a$hash");
        assertThat(details.getAuthorities()).extracting(GrantedAuthority::getAuthority).containsExactly("ROLE_ADMIN");
        assertThat(details.isAccountNonLocked()).isTrue();
        assertThat(details.isEnabled()).isTrue();
    }

    @Test
    void lockedAndDisabledFlagsReachSpringSecurity() {
        when(userRepository.findByEmail("jane@example.com")).thenReturn(Optional.of(user(true, false)));

        UserDetails details = service.loadUserByUsername("jane@example.com");

        assertThat(details.isAccountNonLocked()).isFalse();
        assertThat(details.isEnabled()).isFalse();
    }

    @Test
    void unknownEmailThrowsUsernameNotFound() {
        when(userRepository.findByEmail("ghost@example.com")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.loadUserByUsername("ghost@example.com"))
                .isInstanceOf(UsernameNotFoundException.class);
    }
}
