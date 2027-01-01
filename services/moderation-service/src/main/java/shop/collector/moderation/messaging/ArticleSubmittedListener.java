package shop.collector.moderation.messaging;

import static shop.collector.moderation.messaging.RabbitMqConfiguration.DEAD_LETTER_EXCHANGE;
import static shop.collector.moderation.messaging.RabbitMqConfiguration.DEAD_LETTER_QUEUE;
import static shop.collector.moderation.messaging.RabbitMqConfiguration.DEFAULT_EXCHANGE;
import static shop.collector.moderation.messaging.RabbitMqConfiguration.EVENTS_EXCHANGE;
import static shop.collector.moderation.messaging.RabbitMqConfiguration.EVENTS_QUEUE;
import static shop.collector.moderation.messaging.RabbitMqConfiguration.RETRY_QUEUE;
import static shop.collector.moderation.messaging.RabbitMqConfiguration.SCREENED_ROUTING_KEY;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import java.util.EnumMap;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;
import shop.collector.moderation.ModerationProperties;
import shop.collector.moderation.events.ArticleScreened;
import shop.collector.moderation.events.ArticleSubmitted;
import shop.collector.moderation.events.MessageEnvelope;
import shop.collector.moderation.events.MessageRejectedException;
import shop.collector.moderation.screening.ReasonCode;
import shop.collector.moderation.screening.Screener;
import shop.collector.moderation.screening.ScreeningResult;
import shop.collector.moderation.screening.Verdict;
import tools.jackson.databind.json.JsonMapper;

/**
 * Lit un dépôt, le contrôle, publie le verdict. Finir sans erreur vaut accusé de réception : on ne finit donc qu'après
 * la confirmation de RabbitMQ, pour le verdict comme pour la copie d'un message en échec.
 */
@Component
public class ArticleSubmittedListener {

    static final String RETRY_COUNT_HEADER = "x-retry-count";
    static final String ERROR_HEADER = "x-error";

    private static final Logger log = LoggerFactory.getLogger(ArticleSubmittedListener.class);
    private static final int CONFIRMATION_TIMEOUT_MS = 5_000;

    private final Screener screener;
    private final RabbitTemplate rabbit;
    private final ModerationProperties properties;
    private final Map<Verdict, Counter> screenings = new EnumMap<>(Verdict.class);
    private final Map<ReasonCode, Counter> foundReasons = new EnumMap<>(ReasonCode.class);

    ArticleSubmittedListener(
            Screener screener, RabbitTemplate rabbit, ModerationProperties properties, MeterRegistry metrics) {
        this.screener = screener;
        this.rabbit = rabbit;
        this.properties = properties;
        // Compteurs à zéro dès le démarrage : un graphe ou une alerte voit ainsi la première occurrence.
        for (Verdict verdict : Verdict.values()) {
            screenings.put(verdict, metrics.counter("collector.screenings", "verdict", verdict.name()));
        }
        for (ReasonCode reason : ReasonCode.values()) {
            foundReasons.put(reason, metrics.counter("collector.screening.reasons", "reason", reason.name()));
        }
    }

    @RabbitListener(queues = EVENTS_QUEUE)
    public void onMessage(Message message) {
        try {
            screenAndPublish(message);
        } catch (MessageRejectedException rejection) {
            deadLetter(message, rejection.getMessage());
        } catch (RuntimeException | StackOverflowError failure) {
            // StackOverflowError aussi : échappée, elle arrêterait l'écoute, et le même message reviendrait sans fin.
            log.warn("Échec du traitement", failure);
            // Seulement le nom de l'erreur sur le message : son texte et sa trace sont dans le journal.
            retryOrDeadLetter(message, failure.getClass().getSimpleName());
        } finally {
            MDC.clear();
        }
    }

    private void screenAndPublish(Message message) {
        MessageEnvelope envelope = MessageEnvelope.read(message.getBody());
        MDC.put("correlationId", envelope.correlationId());
        MDC.put("eventId", envelope.eventId().toString());
        ArticleSubmitted article = envelope.articleSubmitted();
        MDC.put("articleId", article.articleId().toString());

        ScreeningResult result = screener.screen(article);
        publish(ArticleScreened.of(article, result, envelope.correlationId()));

        screenings.get(result.verdict()).increment();
        result.reasons().forEach(reason -> foundReasons.get(reason).increment());
        // Ni titre ni description : ils peuvent contenir les coordonnées qu'on vient de trouver.
        log.info("Article contrôlé, révision {} : {} {}", article.revision(), result.verdict(), result.reasons());
    }

    private void publish(ArticleScreened event) {
        Message message = MessageBuilder.withBody(JsonMapper.shared().writeValueAsBytes(event))
                .setContentType(MessageProperties.CONTENT_TYPE_JSON)
                .setMessageId(event.eventId().toString())
                .setType(event.eventType())
                .setCorrelationId(event.correlationId())
                .build();
        sendAndConfirm(EVENTS_EXCHANGE, SCREENED_ROUTING_KEY, message);
    }

    private void retryOrDeadLetter(Message message, String errorName) {
        int retry = retriesAlreadyDone(message) + 1;
        if (retry > properties.maxRetries()) {
            deadLetter(message, "Échec après %d nouveaux essais : %s".formatted(properties.maxRetries(), errorName));
            return;
        }
        message.getMessageProperties().setHeader(RETRY_COUNT_HEADER, retry);
        sendAndConfirm(DEFAULT_EXCHANGE, RETRY_QUEUE, message);
        log.info("Nouvel essai {} sur {}", retry, properties.maxRetries());
    }

    private static int retriesAlreadyDone(Message message) {
        Object header = message.getMessageProperties().getHeader(RETRY_COUNT_HEADER);
        return header instanceof Number count ? count.intValue() : 0;
    }

    private void deadLetter(Message message, String reason) {
        message.getMessageProperties().setHeader(ERROR_HEADER, reason);
        sendAndConfirm(DEAD_LETTER_EXCHANGE, DEAD_LETTER_QUEUE, message);
        log.error("Message mis dans {} : {}", DEAD_LETTER_QUEUE, reason);
    }

    /** Lève une erreur si RabbitMQ ne confirme pas ou ne trouve aucune file : le message reçu n'est alors pas acquitté. */
    private void sendAndConfirm(String exchange, String routingKey, Message message) {
        // Un message reçu a perdu cette marque : sans elle, sa copie disparaîtrait au redémarrage de RabbitMQ.
        message.getMessageProperties().setDeliveryMode(MessageDeliveryMode.PERSISTENT);
        CorrelationData sent = new CorrelationData();
        rabbit.send(exchange, routingKey, message, sent);
        CorrelationData.Confirm answer;
        try {
            answer = sent.getFuture().get(CONFIRMATION_TIMEOUT_MS, TimeUnit.MILLISECONDS);
        } catch (InterruptedException stopping) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Service arrêté avant la confirmation de RabbitMQ", stopping);
        } catch (ExecutionException | TimeoutException noAnswer) {
            throw new IllegalStateException("RabbitMQ n'a pas confirmé l'envoi", noAnswer);
        }
        if (!answer.ack()) {
            throw new IllegalStateException("RabbitMQ a refusé le message : " + answer.reason());
        }
        if (sent.getReturned() != null) {
            throw new IllegalStateException("Aucune file ne reçoit " + routingKey);
        }
    }
}
