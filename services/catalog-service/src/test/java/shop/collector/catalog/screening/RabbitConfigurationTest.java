package shop.collector.catalog.screening;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import java.time.Duration;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.Queue;

class RabbitConfigurationTest {

    private final Declarables topology = new RabbitConfiguration().catalogTopology(Duration.ofSeconds(5));

    @Test
    @DisplayName("les files suivent le contrat : quorum, sauf .retry classique avec 5 s d'attente")
    void queues_follow_the_contract() {
        assertThat(topology.getDeclarablesByType(Queue.class))
                .extracting(Queue::getName, queue -> queue.getArguments().get("x-queue-type"),
                        queue -> queue.getArguments().get("x-message-ttl"), Queue::isDurable)
                .containsExactlyInAnyOrder(
                        tuple("catalog-service.events", "quorum", null, true),
                        tuple("catalog-service.events.retry", null, 5000, true),
                        tuple("catalog-service.events.dlq", "quorum", null, true));
        assertThat(topology.getDeclarablesByType(Binding.class))
                .extracting(Binding::getExchange, Binding::getRoutingKey, Binding::getDestination)
                .containsExactlyInAnyOrder(
                        tuple("collector.events", "article.screened", "catalog-service.events"),
                        tuple("collector.dlx", "catalog-service.events.dlq", "catalog-service.events.dlq"));
    }
}
