package com.spring.app.messaging.event;

import java.time.Instant;

/**
 * A new account was created.
 *
 * <p>Published by {@code AuthServiceImpl.signup} as a Spring application event; forwarded to
 * RabbitMQ after the transaction commits, where it becomes a "send welcome email" task.
 *
 * <p>Carries the email because the consumer has to address the email. Consumers must not log it:
 * log the {@code userId} instead.
 */
public record UserRegisteredEvent(Long userId, String email, String username, Instant occurredAt) {
}
