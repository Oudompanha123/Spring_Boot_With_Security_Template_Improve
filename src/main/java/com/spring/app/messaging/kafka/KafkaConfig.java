package com.spring.app.messaging.kafka;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.CommonErrorHandler;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.FixedBackOff;

/**
 * Kafka topics: an event stream that any number of consumers can read, each at its own pace.
 *
 * <pre>
 *  BookEventKafkaPublisher ──key=bookId──► book-events (3 partitions) ──► BookEventAuditListener (group "spring-app")
 *                                                                            │ fails 3x
 *                                                                            ▼
 *                                                                     book-events.DLT
 * </pre>
 *
 * <p>Unlike a RabbitMQ queue, reading does not remove an event: another consumer group (search
 * indexing, analytics, ...) can subscribe later and replay the topic from the start. Topics are
 * created at startup by Spring's KafkaAdmin if they do not exist. Only active with
 * {@code app.messaging.kafka.enabled=true}.
 */
@Configuration
@ConditionalOnProperty(prefix = "app.messaging.kafka", name = "enabled", havingValue = "true")
public class KafkaConfig {

    public static final String BOOK_EVENTS_TOPIC = "book-events";
    public static final String BOOK_EVENTS_DLT = BOOK_EVENTS_TOPIC + ".DLT";

    private static final int PARTITIONS = 3;

    /** 1 for a single local broker; set KAFKA_REPLICATION_FACTOR=3 on a real cluster. */
    @Value("${app.messaging.kafka.replication-factor:1}")
    private int replicationFactor;

    @Bean
    public NewTopic bookEventsTopic() {
        return TopicBuilder.name(BOOK_EVENTS_TOPIC).partitions(PARTITIONS).replicas(replicationFactor).build();
    }

    /**
     * Same partition count as the source topic: the recoverer below writes each failed record to
     * the same partition number it came from.
     */
    @Bean
    public NewTopic bookEventsDeadLetterTopic() {
        return TopicBuilder.name(BOOK_EVENTS_DLT).partitions(PARTITIONS).replicas(replicationFactor).build();
    }

    /**
     * Retries a failing record twice, one second apart, then publishes it to {@code <topic>.DLT}
     * and moves on, so one bad record cannot block its partition forever. Records that cannot even
     * be deserialized skip the retries and go straight to the DLT. Spring Boot applies this bean
     * to every {@code @KafkaListener}.
     */
    @Bean
    public CommonErrorHandler kafkaErrorHandler(KafkaTemplate<Object, Object> kafkaTemplate) {
        return new DefaultErrorHandler(new DeadLetterPublishingRecoverer(kafkaTemplate), new FixedBackOff(1000L, 2));
    }
}
