package com.spring.app.messaging.event;

import java.time.Instant;

/**
 * A book was created, updated or deleted.
 *
 * <p>Published by {@code BookServiceImpl} as a Spring application event; forwarded to the Kafka
 * topic {@code book-events} after the transaction commits, keyed by {@code bookId} so every event
 * for one book lands on the same partition and is consumed in order.
 *
 * <p>For {@link Type#DELETED} only {@code bookId} is meaningful; the other fields are null.
 */
public record BookEvent(Type type, Long bookId, String title, String author, String isbn, Instant occurredAt) {

    public enum Type { CREATED, UPDATED, DELETED }

    public static BookEvent deleted(Long bookId) {
        return new BookEvent(Type.DELETED, bookId, null, null, null, Instant.now());
    }
}
