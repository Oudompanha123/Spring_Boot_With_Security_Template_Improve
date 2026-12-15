package com.spring.app.messaging.rabbitmq;

import com.spring.app.messaging.event.UserRegisteredEvent;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Consumes the welcome-email task queue.
 *
 * <p>A work queue: with several replicas, each message goes to exactly one of them. If this method
 * throws, the listener retries (spring.rabbitmq.listener.simple.retry in application.yml) and then
 * rejects the message, which RabbitMQ routes to {@code notifications.welcome-email.dlq}.
 *
 * <p>Sending is a stub: plug in a mail service here. Log the user id, never the email address.
 */
@Component
@ConditionalOnProperty(prefix = "app.messaging.rabbitmq", name = "enabled", havingValue = "true")
@Slf4j
public class WelcomeEmailListener {

    @RabbitListener(queues = RabbitMqConfig.WELCOME_EMAIL_QUEUE)
    public void onUserRegistered(UserRegisteredEvent event) {
        // TODO send the email, e.g. mailService.sendWelcome(event.email(), event.username());
        log.info("Welcome email sent (userId={})", event.userId());
    }
}
