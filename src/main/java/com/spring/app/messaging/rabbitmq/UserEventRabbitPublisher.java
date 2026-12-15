package com.spring.app.messaging.rabbitmq;

import com.spring.app.messaging.event.UserRegisteredEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Bridges {@link UserRegisteredEvent} from the application to RabbitMQ.
 *
 * <p>{@code AFTER_COMMIT}: a message is only sent for an account that really exists. Sending
 * inside the transaction would let a consumer act on a signup that later rolled back.
 *
 * <p>A broker failure is logged, not thrown. By this point the account is committed, so failing
 * the signup request would report an error for something that succeeded. The cost is that the
 * welcome email is lost if RabbitMQ is down at that moment; a transactional outbox is the fix if
 * that ever matters.
 */
@Component
@ConditionalOnProperty(prefix = "app.messaging.rabbitmq", name = "enabled", havingValue = "true")
@RequiredArgsConstructor
@Slf4j
public class UserEventRabbitPublisher {

    private final RabbitTemplate rabbitTemplate;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onUserRegistered(UserRegisteredEvent event) {
        try {
            rabbitTemplate.convertAndSend(
                    RabbitMqConfig.NOTIFICATIONS_EXCHANGE, RabbitMqConfig.USER_REGISTERED_KEY, event);
            log.info("Queued welcome email on RabbitMQ (userId={})", event.userId());
        } catch (AmqpException e) {
            log.error("Could not queue welcome email on RabbitMQ (userId={})", event.userId(), e);
        }
    }
}
