package com.spring.app.messaging.kafka;

import com.spring.app.messaging.event.BookEvent;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.stereotype.Component;

/**
 * Example consumer of the {@code book-events} stream: an audit trail.
 *
 * <p>Consumer group {@code spring-app} (spring.kafka.consumer.group-id): the partitions are shared
 * among this application's replicas, so each event is handled once per group. A different service
 * with its own group id would receive every event as well, independently of this one.
 *
 * <p>If this method throws, {@link KafkaConfig#kafkaErrorHandler} retries and then moves the record
 * to {@code book-events.DLT}.
 */
@Component
@ConditionalOnProperty(prefix = "app.messaging.kafka", name = "enabled", havingValue = "true")
@Slf4j
public class BookEventAuditListener {

    @KafkaListener(topics = KafkaConfig.BOOK_EVENTS_TOPIC)
    public void onBookEvent(BookEvent event,
                            @Header(KafkaHeaders.RECEIVED_PARTITION) int partition,
                            @Header(KafkaHeaders.OFFSET) long offset) {
        // Replace with real work: write an audit row, update a search index, notify subscribers, ...
        log.info("Audit: book {} (bookId={}, partition={}, offset={})",
                event.type(), event.bookId(), partition, offset);
    }
}
