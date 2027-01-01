package shop.collector.catalog.screening;

import java.time.Duration;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.ExchangeBuilder;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.rabbit.config.ContainerCustomizer;
import org.springframework.amqp.rabbit.listener.SimpleMessageListenerContainer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Les échanges partagés et les files du catalogue (contracts/README.md). */
@Configuration
public class RabbitConfiguration {

    public static final String EVENTS_EXCHANGE = "collector.events";
    public static final String DEAD_LETTER_EXCHANGE = "collector.dlx";
    public static final String EVENTS_QUEUE = "catalog-service.events";
    public static final String RETRY_QUEUE = EVENTS_QUEUE + ".retry";
    public static final String DEAD_LETTER_QUEUE = EVENTS_QUEUE + ".dlq";
    public static final String SCREENED_ROUTING_KEY = "article.screened";

    @Bean
    Declarables catalogTopology(@Value("${collector.screening.retry-delay}") Duration retryDelay) {
        TopicExchange events = ExchangeBuilder.topicExchange(EVENTS_EXCHANGE).durable(true).build();
        DirectExchange deadLetters = ExchangeBuilder.directExchange(DEAD_LETTER_EXCHANGE).durable(true).build();
        Queue eventsQueue = QueueBuilder.durable(EVENTS_QUEUE)
                .quorum()
                .deadLetterExchange(DEAD_LETTER_EXCHANGE)
                .deadLetterRoutingKey(DEAD_LETTER_QUEUE)
                .build();
        // Personne ne lit cette file : passé le délai, RabbitMQ remet le message dans la file principale.
        Queue retryQueue = QueueBuilder.durable(RETRY_QUEUE)
                .ttl((int) retryDelay.toMillis())
                .deadLetterExchange("")
                .deadLetterRoutingKey(EVENTS_QUEUE)
                .build();
        Queue deadLetterQueue = QueueBuilder.durable(DEAD_LETTER_QUEUE).quorum().build();
        return new Declarables(
                events,
                deadLetters,
                eventsQueue,
                retryQueue,
                deadLetterQueue,
                BindingBuilder.bind(eventsQueue).to(events).with(SCREENED_ROUTING_KEY),
                BindingBuilder.bind(deadLetterQueue).to(deadLetters).with(DEAD_LETTER_QUEUE));
    }

    /** Laisse finir le message en cours à l'arrêt. */
    @Bean
    ContainerCustomizer<SimpleMessageListenerContainer> listenerShutdownTimeout() {
        return container -> container.setShutdownTimeout(Duration.ofSeconds(15).toMillis());
    }
}
