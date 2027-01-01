package shop.collector.catalog.screening;

import static shop.collector.catalog.screening.RabbitConfiguration.DEAD_LETTER_EXCHANGE;
import static shop.collector.catalog.screening.RabbitConfiguration.DEAD_LETTER_QUEUE;
import static shop.collector.catalog.screening.RabbitConfiguration.EVENTS_QUEUE;
import static shop.collector.catalog.screening.RabbitConfiguration.RETRY_QUEUE;

import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import shop.collector.catalog.observability.CorrelationId;

/**
 * Finir sans erreur vaut accusé de réception. Un message en échec est donc recopié avant de finir : dans la file .retry,
 * qui le rend après un délai, ou dans la DLQ.
 */
@Component
class ScreeningListener {

    private static final Logger log = LoggerFactory.getLogger(ScreeningListener.class);

    static final String RETRY_COUNT_HEADER = "x-retry-count";
    static final String ERROR_HEADER = "x-error";
    private static final int CONFIRMATION_TIMEOUT_MS = 5_000;

    private final VerdictService verdicts;
    private final RabbitTemplate rabbit;
    private final int maxRetries;

    ScreeningListener(VerdictService verdicts, RabbitTemplate rabbit,
            @Value("${collector.screening.max-retries}") int maxRetries) {
        this.verdicts = verdicts;
        this.rabbit = rabbit;
        this.maxRetries = maxRetries;
    }

    @RabbitListener(queues = EVENTS_QUEUE)
    void onMessage(Message message) {
        try {
            ArticleScreened event = ArticleScreened.read(message.getBody());
            MDC.put(CorrelationId.LOG_FIELD, event.correlationId());
            MDC.put("eventId", event.eventId().toString());
            verdicts.apply(event.payload());
        } catch (MessageRejectedException rejected) {
            deadLetter(message, rejected.getMessage());
        } catch (RuntimeException failure) {
            log.warn("Échec du traitement", failure);
            retryOrDeadLetter(message, failure.getClass().getSimpleName());
        } finally {
            MDC.clear();
        }
    }

    private void retryOrDeadLetter(Message message, String errorName) {
        Object done = message.getMessageProperties().getHeader(RETRY_COUNT_HEADER);
        int retry = (done instanceof Number count ? count.intValue() : 0) + 1;
        if (retry > maxRetries) {
            deadLetter(message, "Échec après %d nouveaux essais : %s".formatted(maxRetries, errorName));
            return;
        }
        message.getMessageProperties().setHeader(RETRY_COUNT_HEADER, retry);
        copyTo("", RETRY_QUEUE, message);
        log.info("Nouvel essai {} sur {}", retry, maxRetries);
    }

    private void deadLetter(Message message, String reason) {
        message.getMessageProperties().setHeader(ERROR_HEADER, reason);
        copyTo(DEAD_LETTER_EXCHANGE, DEAD_LETTER_QUEUE, message);
        log.error("Message mis en DLQ ({}) : {}", DEAD_LETTER_QUEUE, reason);
    }

    /** Attend la confirmation : sinon l'erreur empêche l'accusé, et RabbitMQ redonne le message. */
    private void copyTo(String exchange, String routingKey, Message message) {
        message.getMessageProperties().setDeliveryMode(MessageDeliveryMode.PERSISTENT);
        CorrelationData copy = new CorrelationData();
        rabbit.send(exchange, routingKey, message, copy);
        try {
            // Un message revenu n'est dans aucune file : l'accuser le perdrait.
            if (!copy.getFuture().get(CONFIRMATION_TIMEOUT_MS, TimeUnit.MILLISECONDS).ack() || copy.getReturned() != null) {
                throw new IllegalStateException("RabbitMQ a refusé la copie du message");
            }
        } catch (InterruptedException stopping) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Service arrêté avant la confirmation de la copie", stopping);
        } catch (ExecutionException | TimeoutException noAnswer) {
            throw new IllegalStateException("RabbitMQ n'a pas confirmé la copie du message", noAnswer);
        }
    }
}
