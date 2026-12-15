package com.spring.app.messaging;

import com.spring.app.dto.request.BookRequest;
import com.spring.app.dto.request.SignupRequest;
import com.spring.app.dto.response.BookResponse;
import com.spring.app.dto.response.UserResponse;
import com.spring.app.messaging.event.BookEvent;
import com.spring.app.messaging.event.UserRegisteredEvent;
import com.spring.app.messaging.kafka.BookEventKafkaPublisher;
import com.spring.app.messaging.rabbitmq.UserEventRabbitPublisher;
import com.spring.app.messaging.rabbitmq.WelcomeEmailListener;
import com.spring.app.messaging.kafka.BookEventAuditListener;
import com.spring.app.service.AuthService;
import com.spring.app.service.BookService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The services announce their changes as application events, which is all the messaging layer
 * needs. Runs with both brokers switched off (the default), so it also proves the app needs
 * neither RabbitMQ nor Kafka to start.
 */
@SpringBootTest
@RecordApplicationEvents
class DomainEventPublicationTest {

    @Autowired
    private AuthService authService;

    @Autowired
    private BookService bookService;

    @Autowired
    private ApplicationEvents events;

    @Autowired
    private ApplicationContext context;

    @Test
    void signupPublishesUserRegistered() {
        SignupRequest request = new SignupRequest();
        String email = "events-" + UUID.randomUUID() + "@example.com";
        request.setEmail(email);
        request.setUsername("events_user");
        request.setPassword("Str0ngPassw0rd!");

        UserResponse user = authService.signup(request);

        List<UserRegisteredEvent> published = events.stream(UserRegisteredEvent.class).toList();
        assertThat(published).singleElement().satisfies(event -> {
            assertThat(event.userId()).isEqualTo(user.getId());
            assertThat(event.email()).isEqualTo(email);
            assertThat(event.occurredAt()).isNotNull();
        });
    }

    @Test
    void bookChangesPublishCreatedUpdatedDeletedInOrder() {
        BookResponse book = bookService.create(new BookRequest("Event Sourcing", "Greg Young", "9780000000001"));
        bookService.update(book.getId(), new BookRequest("Event Sourcing 2e", "Greg Young", "9780000000001"));
        bookService.delete(book.getId());

        List<BookEvent> published = events.stream(BookEvent.class).toList();
        assertThat(published).extracting(BookEvent::type)
                .containsExactly(BookEvent.Type.CREATED, BookEvent.Type.UPDATED, BookEvent.Type.DELETED);
        assertThat(published).allSatisfy(event -> assertThat(event.bookId()).isEqualTo(book.getId()));
        assertThat(published.get(1).title()).isEqualTo("Event Sourcing 2e");
    }

    @Test
    void brokerComponentsAreOffByDefault() {
        assertThat(context.getBeanNamesForType(UserEventRabbitPublisher.class)).isEmpty();
        assertThat(context.getBeanNamesForType(WelcomeEmailListener.class)).isEmpty();
        assertThat(context.getBeanNamesForType(BookEventKafkaPublisher.class)).isEmpty();
        assertThat(context.getBeanNamesForType(BookEventAuditListener.class)).isEmpty();
    }
}
