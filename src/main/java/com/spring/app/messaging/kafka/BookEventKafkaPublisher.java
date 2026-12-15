package com.spring.app.messaging.kafka;

import com.spring.app.messaging.event.BookEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Bridges {@link BookEvent} from the application to the Kafka topic {@code book-events}.
 *
 * <p>Keyed by book id: Kafka keeps order only within a partition, and the key picks the partition,
 * so CREATED, UPDATED and DELETED for one book are always consumed in the order they happened.
 *
 * <p>{@code AFTER_COMMIT} so consumers never see a change that rolled back. Like the RabbitMQ
 * bridge, a send failure is logged rather than thrown, because the database change has already
 * committed and the HTTP request should report it as the success it was.
 */
@Component
@ConditionalOnProperty(prefix = "app.messaging.kafka", name = "enabled", havingValue = "true")
@RequiredArgsConstructor
@Slf4j
public class BookEventKafkaPublisher {

    private final KafkaTemplate<String, Object> kafkaTemplate;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onBookEvent(BookEvent event) {
        String key = String.valueOf(event.bookId());
        try {
            kafkaTemplate.send(KafkaConfig.BOOK_EVENTS_TOPIC, key, event)
                    .whenComplete((result, failure) -> {
                        if (failure != null) {
                            log.error("Could not publish book event to Kafka ({}, bookId={})",
                                    event.type(), event.bookId(), failure);
                        } else {
                            log.debug("Published book event to Kafka ({}, bookId={}, partition={}, offset={})",
                                    event.type(), event.bookId(),
                                    result.getRecordMetadata().partition(), result.getRecordMetadata().offset());
                        }
                    });
        } catch (RuntimeException e) {
            // send() itself throws when the broker's metadata cannot be fetched within
            // max.block.ms (application.yml), e.g. when Kafka is down.
            log.error("Could not publish book event to Kafka ({}, bookId={})", event.type(), event.bookId(), e);
        }
    }
}
