package com.spring.app.mapper;

import com.spring.app.common.ApiResponse;
import com.spring.app.dto.request.BookRequest;
import com.spring.app.dto.response.AuthResponse;
import com.spring.app.dto.response.BookResponse;
import com.spring.app.dto.response.LoginResponse;
import com.spring.app.dto.response.UserResponse;
import com.spring.app.entity.Book;
import com.spring.app.entity.User;
import com.spring.app.enums.Role;
import com.spring.app.messaging.event.BookEvent;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Locale;

import static org.assertj.core.api.Assertions.assertThat;

/** Plain JUnit tests for the entity ↔ DTO mappers. No mocks needed: they are pure functions. */
class MapperTest {

    private static User user() {
        User user = User.builder()
                .email("jane@example.com").username("jane").password("$2a$secret-hash")
                .role(Role.ADMIN).enabled(true).locked(false)
                .build();
        user.setId(1L);
        user.setCreatedAt(Instant.parse("2026-01-01T00:00:00Z"));
        return user;
    }

    // ----- BookMapper -----

    @Test
    void bookToResponseCopiesEveryField() {
        Book book = Book.builder().title("T").author("A").isbn("9780000000000").build();
        book.setId(9L);
        book.setCreatedAt(Instant.parse("2026-01-01T00:00:00Z"));

        BookResponse response = BookMapper.toResponse(book);

        assertThat(response.getId()).isEqualTo(9L);
        assertThat(response.getTitle()).isEqualTo("T");
        assertThat(response.getAuthor()).isEqualTo("A");
        assertThat(response.getIsbn()).isEqualTo("9780000000000");
        assertThat(response.getCreatedAt()).isEqualTo(book.getCreatedAt());
    }

    @Test
    void bookRequestToEntityTrimsTitleAndAuthor() {
        Book book = BookMapper.toEntity(new BookRequest("  Title  ", " Author ", "9780000000000"));

        assertThat(book.getTitle()).isEqualTo("Title");
        assertThat(book.getAuthor()).isEqualTo("Author");
        assertThat(book.getIsbn()).isEqualTo("9780000000000");
        assertThat(book.getId()).isNull();
    }

    @Test
    void bookToEventCarriesTheChangeType() {
        Book book = Book.builder().title("T").author("A").build();
        book.setId(9L);

        BookEvent event = BookMapper.toEvent(BookEvent.Type.UPDATED, book);

        assertThat(event.type()).isEqualTo(BookEvent.Type.UPDATED);
        assertThat(event.bookId()).isEqualTo(9L);
        assertThat(event.occurredAt()).isNotNull();
    }

    // ----- UserMapper -----

    @Test
    void userResponseNeverExposesThePasswordHash() {
        UserResponse response = UserMapper.toResponse(user());

        assertThat(response.getId()).isEqualTo(1L);
        assertThat(response.getEmail()).isEqualTo("jane@example.com");
        assertThat(response.getRole()).isEqualTo(Role.ADMIN);
        assertThat(response.toString()).doesNotContain("$2a$secret-hash");
    }

    // ----- AuthMapper -----

    @Test
    void authResponseDerivesSubAndScopeFromTheRole() {
        AuthResponse response = AuthMapper.toAuthResponse(user(), "access", "refresh", 300L);

        assertThat(response.getTokenType()).isEqualTo("Bearer");
        assertThat(response.getExpiresIn()).isEqualTo(300L);
        assertThat(response.getSub()).isEqualTo("role_admin");
        assertThat(response.getScope()).isEqualTo("ADMIN");
    }

    @Test
    void subIsLowercasedIndependentlyOfTheServerLocale() {
        Locale original = Locale.getDefault();
        try {
            // Turkish lowercases the I in ADMIN to a dotless ı with the default toLowerCase().
            Locale.setDefault(Locale.forLanguageTag("tr-TR"));
            assertThat(AuthMapper.toAuthResponse(user(), "a", "r", 1L).getSub()).isEqualTo("role_admin");
        } finally {
            Locale.setDefault(original);
        }
    }

    @Test
    void loginResponseWrapsTokensInTheStatusResEnvelope() {
        AuthResponse tokens = AuthMapper.toAuthResponse(user(), "access", "refresh", 300L);

        LoginResponse login = AuthMapper.toLoginResponse(tokens);

        assertThat(login.status()).isEqualTo(new ApiResponse.Status(200, "Success"));
        assertThat(login.res().data().accessToken()).isEqualTo("access");
        assertThat(login.res().data().refreshToken()).isEqualTo("refresh");
        assertThat(login.res().sub()).isEqualTo("role_admin");
        assertThat(login.res().scope()).isEqualTo("ADMIN");
    }
}
