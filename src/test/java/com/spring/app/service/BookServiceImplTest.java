package com.spring.app.service;

import com.spring.app.dto.request.BookRequest;
import com.spring.app.dto.response.BookResponse;
import com.spring.app.entity.Book;
import com.spring.app.exception.ApiException;
import com.spring.app.exception.ErrorCode;
import com.spring.app.messaging.event.BookEvent;
import com.spring.app.repository.BookRepository;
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
import org.springframework.data.domain.Sort;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Unit tests for {@link BookServiceImpl}: the repository and event publisher are Mockito mocks,
 * so these run in milliseconds and test only the service's own logic.
 */
@ExtendWith(MockitoExtension.class)
class BookServiceImplTest {

    @Mock
    private BookRepository bookRepository;

    @Mock
    private ApplicationEventPublisher events;

    @InjectMocks
    private BookServiceImpl bookService;

    @Captor
    private ArgumentCaptor<Book> bookCaptor;

    @Captor
    private ArgumentCaptor<BookEvent> eventCaptor;

    private static Book book(Long id, String title) {
        Book book = Book.builder().title(title).author("Author").isbn("9780000000000").build();
        book.setId(id);
        return book;
    }

    @Nested
    @DisplayName("findAll")
    class FindAll {

        @Test
        void returnsEveryBookSortedById() {
            when(bookRepository.findAll(Sort.by(Sort.Direction.ASC, "id")))
                    .thenReturn(List.of(book(1L, "A"), book(2L, "B")));

            List<BookResponse> result = bookService.findAll();

            assertThat(result).extracting(BookResponse::getId).containsExactly(1L, 2L);
            assertThat(result).extracting(BookResponse::getTitle).containsExactly("A", "B");
        }

        @Test
        void returnsEmptyListWhenThereAreNoBooks() {
            when(bookRepository.findAll(any(Sort.class))).thenReturn(List.of());

            assertThat(bookService.findAll()).isEmpty();
        }
    }

    @Nested
    @DisplayName("findById")
    class FindById {

        @Test
        void returnsTheBook() {
            when(bookRepository.findById(7L)).thenReturn(Optional.of(book(7L, "Clean Code")));

            BookResponse result = bookService.findById(7L);

            assertThat(result.getId()).isEqualTo(7L);
            assertThat(result.getTitle()).isEqualTo("Clean Code");
        }

        @Test
        void missingBookIsB001NotFound() {
            when(bookRepository.findById(99L)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> bookService.findById(99L))
                    .isInstanceOf(ApiException.class)
                    .satisfies(e -> {
                        ApiException api = (ApiException) e;
                        assertThat(api.getErrorCode()).isEqualTo(ErrorCode.BOOK_NOT_FOUND);
                        assertThat(api.getClientMessage()).isEqualTo("Book not found: 99");
                    });
        }
    }

    @Nested
    @DisplayName("create")
    class Create {

        @Test
        void trimsInputSavesAndPublishesCreated() {
            when(bookRepository.save(any(Book.class))).thenAnswer(inv -> {
                Book saved = inv.getArgument(0);
                saved.setId(10L);
                return saved;
            });

            BookResponse result = bookService.create(new BookRequest("  Refactoring  ", "  Fowler ", "9780134757599"));

            verify(bookRepository).save(bookCaptor.capture());
            assertThat(bookCaptor.getValue().getTitle()).isEqualTo("Refactoring");
            assertThat(bookCaptor.getValue().getAuthor()).isEqualTo("Fowler");
            assertThat(result.getId()).isEqualTo(10L);

            verify(events).publishEvent(eventCaptor.capture());
            assertThat(eventCaptor.getValue().type()).isEqualTo(BookEvent.Type.CREATED);
            assertThat(eventCaptor.getValue().bookId()).isEqualTo(10L);
        }
    }

    @Nested
    @DisplayName("update")
    class Update {

        @Test
        void changesFieldsSavesAndPublishesUpdated() {
            Book existing = book(5L, "Old title");
            when(bookRepository.findById(5L)).thenReturn(Optional.of(existing));
            when(bookRepository.save(existing)).thenReturn(existing);

            BookResponse result = bookService.update(5L, new BookRequest(" New title ", "New author", "9780000000001"));

            assertThat(result.getTitle()).isEqualTo("New title");
            assertThat(existing.getAuthor()).isEqualTo("New author");
            assertThat(existing.getIsbn()).isEqualTo("9780000000001");

            verify(events).publishEvent(eventCaptor.capture());
            assertThat(eventCaptor.getValue().type()).isEqualTo(BookEvent.Type.UPDATED);
            assertThat(eventCaptor.getValue().title()).isEqualTo("New title");
        }

        @Test
        void missingBookIsNotFoundAndNothingIsSavedOrPublished() {
            when(bookRepository.findById(5L)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> bookService.update(5L, new BookRequest("T", "A", null)))
                    .isInstanceOf(ApiException.class)
                    .extracting(e -> ((ApiException) e).getErrorCode())
                    .isEqualTo(ErrorCode.BOOK_NOT_FOUND);

            verify(bookRepository, never()).save(any());
            verifyNoInteractions(events);
        }
    }

    @Nested
    @DisplayName("delete")
    class Delete {

        @Test
        void deletesAndPublishesDeleted() {
            Book existing = book(3L, "Gone");
            when(bookRepository.findById(3L)).thenReturn(Optional.of(existing));

            bookService.delete(3L);

            verify(bookRepository).delete(existing);
            verify(events).publishEvent(eventCaptor.capture());
            assertThat(eventCaptor.getValue().type()).isEqualTo(BookEvent.Type.DELETED);
            assertThat(eventCaptor.getValue().bookId()).isEqualTo(3L);
        }

        @Test
        void missingBookIsNotFoundRatherThanASilentSuccess() {
            when(bookRepository.findById(3L)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> bookService.delete(3L)).isInstanceOf(ApiException.class);

            verify(bookRepository, never()).delete(any());
            verifyNoInteractions(events);
        }
    }
}
