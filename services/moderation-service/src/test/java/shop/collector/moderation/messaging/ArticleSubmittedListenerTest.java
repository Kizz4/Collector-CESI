package shop.collector.moderation.messaging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.params.provider.Arguments.argumentSet;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doCallRealMethod;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static shop.collector.moderation.messaging.RabbitMqConfiguration.DEAD_LETTER_QUEUE;
import static shop.collector.moderation.messaging.RabbitMqConfiguration.EVENTS_EXCHANGE;
import static shop.collector.moderation.messaging.RabbitMqConfiguration.EVENTS_QUEUE;
import static shop.collector.moderation.messaging.RabbitMqConfiguration.SCREENED_ROUTING_KEY;
import static shop.collector.moderation.messaging.RabbitMqConfiguration.SUBMITTED_ROUTING_KEY;

import io.micrometer.core.instrument.MeterRegistry;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.FieldSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.amqp.core.AmqpAdmin;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.client.RestTestClient;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.rabbitmq.RabbitMQContainer;
import shop.collector.moderation.screening.Screener;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/** Ce que devient un message reçu, avec un vrai RabbitMQ : contrôlé, réessayé ou mis de côté. */
@Testcontainers
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        // Au lieu de 5 s : les trois nouveaux essais tiennent dans deux secondes.
        properties = "moderation.retry-delay=300ms")
@ExtendWith(OutputCaptureExtension.class)
class ArticleSubmittedListenerTest {

    @Container
    @ServiceConnection
    private static final RabbitMQContainer RABBIT_MQ = new RabbitMQContainer("rabbitmq:4.4.2-management-alpine");

    /** La file que le catalogue déclare de son côté. */
    private static final String CATALOG_QUEUE = "catalog-service.events";

    private static final Binding CATALOG_BINDING = new Binding(
            CATALOG_QUEUE, Binding.DestinationType.QUEUE, EVENTS_EXCHANGE, SCREENED_ROUTING_KEY, null);

    private static final Duration PATIENCE = Duration.ofSeconds(20);

    @Autowired
    private RabbitTemplate rabbit;

    @Autowired
    private AmqpAdmin admin;

    @Autowired
    private MeterRegistry metrics;

    @MockitoSpyBean
    private Screener screener;

    @LocalServerPort
    private int port;

    @BeforeEach
    void declareCatalogQueue() {
        admin.declareQueue(QueueBuilder.durable(CATALOG_QUEUE).build());
        admin.declareBinding(CATALOG_BINDING);
        for (String queue : List.of(EVENTS_QUEUE, CATALOG_QUEUE, DEAD_LETTER_QUEUE)) {
            admin.purgeQueue(queue);
        }
    }

    @AfterEach
    void restoreScreener() {
        doCallRealMethod().when(screener).screen(any());
    }

    static final List<Arguments> SUBMISSIONS = List.of(
            argumentSet("US2.4 article conforme", submitted(), "APPROVED", "[]"),
            argumentSet("US2.1 téléphone", withPayload("title", "Figurine 06 12 34 56 78"), "REJECTED",
                    "[\"PHONE_FOUND\"]"),
            argumentSet("US2.2 description courte", withPayload("description", "Courte."), "REJECTED",
                    "[\"DESCRIPTION_TOO_SHORT\"]"),
            argumentSet("US2.3 prix au-dessus du plafond", submitted().set("payload",
                    ((ObjectNode) submitted().get("payload")).put("price", 900)), "NEEDS_REVIEW",
                    "[\"PRICE_ABOVE_CEILING\"]"));

    @ParameterizedTest
    @FieldSource("SUBMISSIONS")
    void should_publish_a_verdict(JsonNode message, String verdict, String reasons, CapturedOutput output) {
        send(message.toString());

        Message answer = receive(CATALOG_QUEUE);

        String json = new String(answer.getBody(), StandardCharsets.UTF_8);
        assertThat(Contracts.errors("article-screened", json)).isEmpty();
        JsonNode screened = JsonMapper.shared().readTree(json);
        assertThat(screened.at("/payload/verdict").asString()).isEqualTo(verdict);
        assertThat(screened.at("/payload/reasons").toString()).isEqualTo(reasons);
        assertThat(screened.at("/payload/articleId")).isEqualTo(message.at("/payload/articleId"));
        String correlationId = message.get("correlationId").asString();
        assertThat(screened.get("correlationId").asString()).isEqualTo(correlationId);
        assertThat(answer.getMessageProperties().getCorrelationId()).isEqualTo(correlationId);
        assertThat(answer.getMessageProperties().getMessageId()).isEqualTo(screened.get("eventId").asString());
        assertThat(answer.getMessageProperties().getType()).isEqualTo("ArticleScreened");
        assertThat(answer.getMessageProperties().getContentType()).isEqualTo("application/json");
        await().atMost(PATIENCE).untilAsserted(() -> assertThat(output.getOut().lines())
                .anyMatch(line -> line.startsWith("{") && line.contains("Article contrôlé")
                        && line.contains("\"correlationId\":\"" + correlationId + "\"")));
    }

    static final List<Arguments> UNTREATABLE = List.of(
            argumentSet("JSON coupé", "{\"eventId\": "),
            argumentSet("champ d'enveloppe manquant", submitted().without("correlationId").toString()),
            argumentSet("identifiant vide", submitted().put("eventId", "").toString()),
            argumentSet("type inconnu", submitted().put("eventType", "ArticleSold").toString()),
            argumentSet("version inconnue", submitted().put("eventVersion", 2).toString()),
            argumentSet("contenu incomplet", submitted().set("payload",
                    ((ObjectNode) submitted().get("payload")).without("price")).toString()),
            argumentSet("révision nulle", submitted().set("payload",
                    ((ObjectNode) submitted().get("payload")).put("revision", 0)).toString()));

    @ParameterizedTest
    @FieldSource("UNTREATABLE")
    void should_set_aside_at_once_a_message_it_cannot_read(String body) {
        send(body);

        Message dead = receive(DEAD_LETTER_QUEUE);

        assertThat(new String(dead.getBody(), StandardCharsets.UTF_8)).isEqualTo(body);
        assertThat((Object) dead.getMessageProperties().getHeader("x-error")).isNotNull();
        assertThat((Object) dead.getMessageProperties().getHeader("x-retry-count")).isNull();
        assertThat(rabbit.receive(CATALOG_QUEUE)).isNull();
    }

    @Test
    void should_retry_a_passing_failure_and_then_succeed() {
        doThrow(new IllegalStateException("panne")).doCallRealMethod().when(screener).screen(any());

        send(submitted().toString());

        assertThat(receive(CATALOG_QUEUE)).isNotNull();
        verify(screener, times(2)).screen(any());
    }

    /** Une erreur qui échappe à l'écoute l'arrête : RabbitMQ redonne le message, et le service retombe sans fin. */
    @ParameterizedTest
    @ValueSource(classes = {IllegalStateException.class, StackOverflowError.class})
    void should_set_aside_after_three_retries(Class<? extends Throwable> failure) {
        doThrow(failure).when(screener).screen(any());

        send(submitted().toString());

        Message dead = receive(DEAD_LETTER_QUEUE);
        assertThat((Integer) dead.getMessageProperties().getHeader("x-retry-count")).isEqualTo(3);
        verify(screener, times(4)).screen(any());
    }

    /** Sans file pour le recevoir, un verdict confirmé par RabbitMQ serait perdu : le dépôt doit rester quelque part. */
    @Test
    void should_not_acknowledge_when_the_verdict_reaches_no_queue() {
        admin.removeBinding(CATALOG_BINDING);

        send(submitted().toString());

        assertThat(receive(DEAD_LETTER_QUEUE)).isNotNull();
    }

    @Test
    void should_expose_probes_and_business_metrics() {
        double before = metrics.counter("collector.screenings", "verdict", "APPROVED").count();
        send(submitted().toString());
        receive(CATALOG_QUEUE);
        await().atMost(PATIENCE).untilAsserted(() -> assertThat(
                        metrics.counter("collector.screenings", "verdict", "APPROVED").count())
                .isEqualTo(before + 1));

        RestTestClient http = RestTestClient.bindToServer().baseUrl("http://localhost:" + port).build();
        http.get().uri("/actuator/health/liveness").exchange().expectStatus().isOk();
        http.get().uri("/actuator/health/readiness").exchange().expectStatus().isOk();
        assertThat(http.get().uri("/actuator/prometheus").exchange()
                        .expectStatus().isOk()
                        .returnResult(String.class)
                        .getResponseBody())
                .contains("collector_screenings_total{verdict=\"APPROVED\"}")
                .contains("collector_screening_reasons_total{reason=\"PHONE_FOUND\"}");
    }

    private void send(String body) {
        rabbit.send(
                EVENTS_EXCHANGE,
                SUBMITTED_ROUTING_KEY,
                MessageBuilder.withBody(body.getBytes(StandardCharsets.UTF_8)).build());
    }

    private Message receive(String queue) {
        Message message = rabbit.receive(queue, PATIENCE.toMillis());
        assertThat(message).as("message dans %s", queue).isNotNull();
        return message;
    }

    private static ObjectNode submitted() {
        return (ObjectNode) JsonMapper.shared().readTree(Contracts.example("article-submitted"));
    }

    private static ObjectNode withPayload(String field, String value) {
        ObjectNode message = submitted();
        ((ObjectNode) message.get("payload")).put(field, value);
        return message;
    }
}
