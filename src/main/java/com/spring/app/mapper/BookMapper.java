package com.spring.app.mapper;

import com.spring.app.dto.request.BookRequest;
import com.spring.app.dto.response.BookResponse;
import com.spring.app.entity.Book;

/** Converts between {@link Book} and its request/response DTOs. */
public final class BookMapper {

    private BookMapper() {
    }

    public static BookResponse toResponse(Book book) {
        return BookResponse.builder()
                .id(book.getId())
                .title(book.getTitle())
                .author(book.getAuthor())
                .isbn(book.getIsbn())
                .createdAt(book.getCreatedAt())
                .build();
    }

    public static Book toEntity(BookRequest request) {
        Book book = new Book();
        updateEntity(book, request);
        return book;
    }

    /** Copies the editable fields of {@code request} onto an existing {@code book}. */
    public static void updateEntity(Book book, BookRequest request) {
        book.setTitle(request.getTitle().trim());
        book.setAuthor(request.getAuthor().trim());
        book.setIsbn(request.getIsbn());
    }
}
