package shop.collector.catalog.outbox;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionOperations;
import shop.collector.catalog.screening.RabbitConfiguration;

/**
 * Envoie les événements notés. « skip locked » laisse plusieurs copies du service tourner sans se gêner.
 * Une ligne n'est marquée envoyée qu'après la confirmation de RabbitMQ : au pire le message part deux fois.
 */
@Component
class OutboxPublisher {

    private static final Logger log = LoggerFactory.getLogger(OutboxPublisher.class);

    private static final int BATCH_SIZE = 50;
    private static final int CONFIRMATION_TIMEOUT_MS = 5_000;

    private final JdbcClient jdbc;
    private final RabbitTemplate rabbit;
    private final TransactionOperations transaction;
    /** Pour n'écrire qu'une ligne au début d'une panne, pas deux par seconde. */
    private volatile boolean failing;

    OutboxPublisher(JdbcClient jdbc, RabbitTemplate rabbit, TransactionOperations transaction, MeterRegistry metrics) {
        this.jdbc = jdbc;
        this.rabbit = rabbit;
        this.transaction = transaction;
        // Un message revenu se voit dans sa confirmation ; sans ce rappel, Spring écrit un avertissement à chaque essai.
        rabbit.setReturnsCallback(returned -> log.debug("Message revenu : {}", returned.getReplyText()));
        Gauge.builder("collector.outbox.pending", this, OutboxPublisher::countPending).register(metrics);
    }

    private record Pending(UUID id, String routingKey, String eventType, String correlationId, String payload) {
    }

    private record Sent(Pending event, CorrelationData confirmation) {
    }

    @Scheduled(fixedDelayString = "${collector.outbox.delay}")
    void publishPending() {
        transaction.executeWithoutResult(status -> {
            List<Pending> pending = jdbc.sql("""
                            select id, routing_key, event_type, correlation_id, payload from outbox_event
                            where sent_at is null order by created_at limit ? for update skip locked""")
                    .param(BATCH_SIZE)
                    .query((row, number) -> new Pending(row.getObject("id", UUID.class), row.getString("routing_key"),
                            row.getString("event_type"), row.getString("correlation_id"), row.getString("payload")))
                    .list();
            if (pending.isEmpty()) {
                return;
            }
            List<Sent> sent = send(pending);
            int confirmed = 0;
            for (Sent one : sent) {
                if (isDelivered(one.confirmation())) {
                    jdbc.sql("update outbox_event set sent_at = now() where id = ?").param(one.event().id()).update();
                    confirmed++;
                }
            }
            report(confirmed == pending.size(), pending.size() - confirmed);
        });
    }

    private List<Sent> send(List<Pending> pending) {
        List<Sent> sent = new ArrayList<>();
        for (Pending event : pending) {
            CorrelationData confirmation = new CorrelationData(event.id().toString());
            try {
                rabbit.send(RabbitConfiguration.EVENTS_EXCHANGE, event.routingKey(), toMessage(event), confirmation);
            } catch (AmqpException unreachable) {
                log.debug("Envoi impossible", unreachable);
                return sent;
            }
            sent.add(new Sent(event, confirmation));
        }
        return sent;
    }

    private static Message toMessage(Pending event) {
        return MessageBuilder.withBody(event.payload().getBytes(StandardCharsets.UTF_8))
                .setContentType(MessageProperties.CONTENT_TYPE_JSON)
                .setMessageId(event.id().toString())
                .setType(event.eventType())
                .setCorrelationId(event.correlationId())
                .setDeliveryMode(MessageDeliveryMode.PERSISTENT)
                .build();
    }

    /** Confirmé et rangé dans une file : un message revenu (aucune file liée) reste à envoyer. */
    private static boolean isDelivered(CorrelationData confirmation) {
        try {
            return confirmation.getFuture().get(CONFIRMATION_TIMEOUT_MS, TimeUnit.MILLISECONDS).ack()
                    && confirmation.getReturned() == null;
        } catch (InterruptedException stopping) {
            Thread.currentThread().interrupt();
            return false;
        } catch (ExecutionException | TimeoutException noAnswer) {
            return false;
        }
    }

    private void report(boolean allSent, int left) {
        if (!allSent && !failing) {
            log.warn("RabbitMQ ne prend pas les événements : {} gardés dans l'outbox, nouvel essai en continu", left);
        } else if (allSent && failing) {
            log.info("Envoi des événements rétabli");
        }
        failing = !allSent;
    }

    private double countPending() {
        return jdbc.sql("select count(*) from outbox_event where sent_at is null").query(Long.class).single();
    }
}
