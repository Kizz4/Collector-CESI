package shop.collector.moderation.messaging;

import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.ExchangeBuilder;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import shop.collector.moderation.ModerationProperties;

/** Les noms RabbitMQ du service et ce qu'il déclare au démarrage (contracts/README.md). */
@Configuration
public class RabbitMqConfiguration {

    public static final String EVENTS_EXCHANGE = "collector.events";
    public static final String DEAD_LETTER_EXCHANGE = "collector.dlx";
    /** L'échange sans nom range un message dans la file dont on lui donne le nom. */
    public static final String DEFAULT_EXCHANGE = "";

    public static final String EVENTS_QUEUE = "moderation-service.events";
    public static final String RETRY_QUEUE = EVENTS_QUEUE + ".retry";
    public static final String DEAD_LETTER_QUEUE = EVENTS_QUEUE + ".dlq";

    public static final String SUBMITTED_ROUTING_KEY = "article.submitted";
    public static final String SCREENED_ROUTING_KEY = "article.screened";

    @Bean
    Declarables exchangesAndQueues(ModerationProperties properties) {
        TopicExchange events = ExchangeBuilder.topicExchange(EVENTS_EXCHANGE).durable(true).build();
        DirectExchange deadLetters = ExchangeBuilder.directExchange(DEAD_LETTER_EXCHANGE).durable(true).build();

        Queue eventsQueue = QueueBuilder.durable(EVENTS_QUEUE)
                .quorum()
                .deadLetterExchange(DEAD_LETTER_EXCHANGE)
                .deadLetterRoutingKey(DEAD_LETTER_QUEUE)
                .build();
        // Personne ne lit cette file : passé le délai, RabbitMQ remet le message dans la file principale.
        Queue retryQueue = QueueBuilder.durable(RETRY_QUEUE)
                .ttl((int) properties.retryDelay().toMillis())
                .deadLetterExchange(DEFAULT_EXCHANGE)
                .deadLetterRoutingKey(EVENTS_QUEUE)
                .build();
        Queue deadLetterQueue = QueueBuilder.durable(DEAD_LETTER_QUEUE).quorum().build();

        return new Declarables(
                events,
                deadLetters,
                eventsQueue,
                retryQueue,
                deadLetterQueue,
                BindingBuilder.bind(eventsQueue).to(events).with(SUBMITTED_ROUTING_KEY),
                BindingBuilder.bind(deadLetterQueue).to(deadLetters).with(DEAD_LETTER_QUEUE));
    }
}
