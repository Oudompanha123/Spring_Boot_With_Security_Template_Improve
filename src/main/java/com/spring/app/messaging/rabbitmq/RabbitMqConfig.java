package com.spring.app.messaging.rabbitmq;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.ExchangeBuilder;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * RabbitMQ topology: task queues for work that should happen once, in the background.
 *
 * <pre>
 *  publisher ──► app.notifications (topic) ──user.registered──► notifications.welcome-email ──► WelcomeEmailListener
 *                                                                        │ fails 3x (see application.yml retry)
 *                                                                        ▼
 *                app.notifications.dlx (direct) ───────────────► notifications.welcome-email.dlq
 * </pre>
 *
 * <p>Declared by Spring's RabbitAdmin on first connection; redeclaring an identical topology is a
 * no-op, so every replica can run this safely. Only active with
 * {@code app.messaging.rabbitmq.enabled=true}.
 */
@Configuration
@ConditionalOnProperty(prefix = "app.messaging.rabbitmq", name = "enabled", havingValue = "true")
public class RabbitMqConfig {

    public static final String NOTIFICATIONS_EXCHANGE = "app.notifications";
    public static final String DEAD_LETTER_EXCHANGE = "app.notifications.dlx";

    public static final String USER_REGISTERED_KEY = "user.registered";

    public static final String WELCOME_EMAIL_QUEUE = "notifications.welcome-email";
    public static final String WELCOME_EMAIL_DLQ = WELCOME_EMAIL_QUEUE + ".dlq";

    @Bean
    public TopicExchange notificationsExchange() {
        return ExchangeBuilder.topicExchange(NOTIFICATIONS_EXCHANGE).durable(true).build();
    }

    @Bean
    public DirectExchange deadLetterExchange() {
        return ExchangeBuilder.directExchange(DEAD_LETTER_EXCHANGE).durable(true).build();
    }

    /** Durable, and dead-letters rejected messages instead of dropping or endlessly requeueing them. */
    @Bean
    public Queue welcomeEmailQueue() {
        return QueueBuilder.durable(WELCOME_EMAIL_QUEUE)
                .deadLetterExchange(DEAD_LETTER_EXCHANGE)
                .deadLetterRoutingKey(WELCOME_EMAIL_DLQ)
                .build();
    }

    /** Where messages land after their retries are used up, for inspection or manual replay. */
    @Bean
    public Queue welcomeEmailDeadLetterQueue() {
        return QueueBuilder.durable(WELCOME_EMAIL_DLQ).build();
    }

    @Bean
    public Binding welcomeEmailBinding(Queue welcomeEmailQueue, TopicExchange notificationsExchange) {
        return BindingBuilder.bind(welcomeEmailQueue).to(notificationsExchange).with(USER_REGISTERED_KEY);
    }

    @Bean
    public Binding welcomeEmailDeadLetterBinding(Queue welcomeEmailDeadLetterQueue, DirectExchange deadLetterExchange) {
        return BindingBuilder.bind(welcomeEmailDeadLetterQueue).to(deadLetterExchange).with(WELCOME_EMAIL_DLQ);
    }

    /**
     * JSON on the wire instead of Java serialization: readable in the management UI, consumable by
     * non-Java services, and not a deserialization attack surface. Spring Boot applies this bean to
     * both RabbitTemplate and the listener containers. Uses the application's ObjectMapper, so
     * {@code Instant} fields serialize the same way as in the REST API.
     */
    @Bean
    public MessageConverter rabbitMessageConverter(ObjectMapper objectMapper) {
        return new Jackson2JsonMessageConverter(objectMapper);
    }
}
