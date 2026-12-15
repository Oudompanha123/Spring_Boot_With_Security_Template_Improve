package com.spring.app.messaging;

import com.spring.app.messaging.event.BookEvent;
import com.spring.app.messaging.event.UserRegisteredEvent;
import com.spring.app.messaging.kafka.BookEventKafkaPublisher;
import com.spring.app.messaging.kafka.KafkaConfig;
import com.spring.app.messaging.rabbitmq.RabbitMqConfig;
import com.spring.app.messaging.rabbitmq.UserEventRabbitPublisher;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.AmqpConnectException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.kafka.KafkaException;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;

import java.net.ConnectException;
import java.time.Instant;
import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** The bridges route to the right exchange/topic, and a broker outage never fails the request. */
class MessagingPublisherTest {

    private final UserRegisteredEvent userRegistered =
            new UserRegisteredEvent(7L, "jane@example.com", "jane", Instant.now());

    private final BookEvent bookCreated =
            new BookEvent(BookEvent.Type.CREATED, 42L, "Title", "Author", "isbn", Instant.now());

    // ----- RabbitMQ -----

    @Test
    void userRegisteredGoesToTheNotificationsExchangeWithItsRoutingKey() {
        RabbitTemplate rabbit = mock(RabbitTemplate.class);

        new UserEventRabbitPublisher(rabbit).onUserRegistered(userRegistered);

        verify(rabbit).convertAndSend(
                RabbitMqConfig.NOTIFICATIONS_EXCHANGE, RabbitMqConfig.USER_REGISTERED_KEY, userRegistered);
    }

    @Test
    void rabbitOutageIsLoggedNotThrown() {
        RabbitTemplate rabbit = mock(RabbitTemplate.class);
        doThrow(new AmqpConnectException(new ConnectException("refused")))
                .when(rabbit).convertAndSend(anyString(), anyString(), any(Object.class));

        assertThatCode(() -> new UserEventRabbitPublisher(rabbit).onUserRegistered(userRegistered))
                .doesNotThrowAnyException();
    }

    // ----- Kafka -----

    @Test
    @SuppressWarnings("unchecked")
    void bookEventGoesToBookEventsKeyedByBookId() {
        KafkaTemplate<String, Object> kafka = mock(KafkaTemplate.class);
        when(kafka.send(anyString(), anyString(), any()))
                .thenReturn(CompletableFuture.<SendResult<String, Object>>completedFuture(null).toCompletableFuture()
                        .thenApply(r -> null));

        new BookEventKafkaPublisher(kafka).onBookEvent(bookCreated);

        // Same key for every event of one book -> same partition -> consumed in order.
        verify(kafka).send(eq(KafkaConfig.BOOK_EVENTS_TOPIC), eq("42"), eq(bookCreated));
    }

    @Test
    @SuppressWarnings("unchecked")
    void kafkaOutageIsLoggedNotThrown() {
        KafkaTemplate<String, Object> kafka = mock(KafkaTemplate.class);
        when(kafka.send(anyString(), anyString(), any())).thenThrow(new KafkaException("metadata timeout"));

        assertThatCode(() -> new BookEventKafkaPublisher(kafka).onBookEvent(bookCreated))
                .doesNotThrowAnyException();
    }

    @Test
    @SuppressWarnings("unchecked")
    void failedAsyncSendIsLoggedNotThrown() {
        KafkaTemplate<String, Object> kafka = mock(KafkaTemplate.class);
        when(kafka.send(anyString(), anyString(), any()))
                .thenReturn(CompletableFuture.failedFuture(new KafkaException("broker gone")));

        assertThatCode(() -> new BookEventKafkaPublisher(kafka).onBookEvent(bookCreated))
                .doesNotThrowAnyException();
    }
}
