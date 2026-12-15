package com.spring.app.messaging;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.spring.app.messaging.kafka.BookEventAuditListener;
import com.spring.app.messaging.kafka.BookEventKafkaPublisher;
import com.spring.app.messaging.kafka.KafkaConfig;
import com.spring.app.messaging.rabbitmq.RabbitMqConfig;
import com.spring.app.messaging.rabbitmq.UserEventRabbitPublisher;
import com.spring.app.messaging.rabbitmq.WelcomeEmailListener;
import org.apache.kafka.clients.admin.NewTopic;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.kafka.core.KafkaTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

/**
 * Each broker's beans exist exactly when its flag is on. Uses mocked templates, so no broker is
 * contacted: this checks wiring and topology, not connectivity.
 */
class MessagingConfigToggleTest {

    private final ApplicationContextRunner rabbit = new ApplicationContextRunner()
            .withBean(ObjectMapper.class, ObjectMapper::new)
            .withBean(RabbitTemplate.class, () -> mock(RabbitTemplate.class))
            .withUserConfiguration(RabbitMqConfig.class, UserEventRabbitPublisher.class, WelcomeEmailListener.class);

    @SuppressWarnings("unchecked")
    private final ApplicationContextRunner kafka = new ApplicationContextRunner()
            .withBean(KafkaTemplate.class, () -> mock(KafkaTemplate.class))
            .withUserConfiguration(KafkaConfig.class, BookEventKafkaPublisher.class, BookEventAuditListener.class);

    @Test
    void rabbitBeansOnlyWhenEnabled() {
        rabbit.run(ctx -> assertThat(ctx).doesNotHaveBean(RabbitMqConfig.class)
                .doesNotHaveBean(UserEventRabbitPublisher.class));

        rabbit.withPropertyValues("app.messaging.rabbitmq.enabled=true").run(ctx -> {
            assertThat(ctx).hasSingleBean(UserEventRabbitPublisher.class).hasSingleBean(WelcomeEmailListener.class);
            assertThat(ctx.getBeansOfType(Queue.class).values()).extracting(Queue::getName)
                    .containsExactlyInAnyOrder(RabbitMqConfig.WELCOME_EMAIL_QUEUE, RabbitMqConfig.WELCOME_EMAIL_DLQ);
            Queue main = ctx.getBean("welcomeEmailQueue", Queue.class);
            assertThat(main.getArguments()).containsEntry("x-dead-letter-exchange", RabbitMqConfig.DEAD_LETTER_EXCHANGE);
        });
    }

    @Test
    void kafkaBeansOnlyWhenEnabled() {
        kafka.run(ctx -> assertThat(ctx).doesNotHaveBean(KafkaConfig.class)
                .doesNotHaveBean(BookEventKafkaPublisher.class));

        kafka.withPropertyValues("app.messaging.kafka.enabled=true").run(ctx -> {
            assertThat(ctx).hasSingleBean(BookEventKafkaPublisher.class).hasSingleBean(BookEventAuditListener.class);
            assertThat(ctx.getBeansOfType(NewTopic.class).values()).extracting(NewTopic::name)
                    .containsExactlyInAnyOrder(KafkaConfig.BOOK_EVENTS_TOPIC, KafkaConfig.BOOK_EVENTS_DLT);
            assertThat(ctx.getBean("bookEventsTopic", NewTopic.class).numPartitions()).isEqualTo(3);
        });
    }
}
