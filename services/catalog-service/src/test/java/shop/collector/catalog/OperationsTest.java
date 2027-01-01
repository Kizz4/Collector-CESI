package shop.collector.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.net.URI;
import java.net.http.HttpRequest;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.amqp.core.Message;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import shop.collector.catalog.support.IntegrationTest;
import shop.collector.catalog.support.Tokens;

/** Ce qui sert à l'exploitation : port de gestion, mesures, corrélation, journaux, refus par défaut. */
@ExtendWith(OutputCaptureExtension.class)
class OperationsTest extends IntegrationTest {

    @Value("${local.management.port}")
    private int managementPort;

    private Reply management(String path) {
        return send(HttpRequest.newBuilder(URI.create("http://localhost:" + managementPort + path)));
    }

    @Test
    @DisplayName("les sondes répondent sur le port de gestion, sans jeton, et pas sur le port de l'API")
    void probes_are_on_the_management_port() {
        assertThat(management("/actuator/health/liveness").status()).isEqualTo(200);
        assertThat(management("/actuator/health/readiness").status()).isEqualTo(200);
        assertThat(get("/actuator/health/readiness", null).status()).isEqualTo(404);
        assertThat(get("/actuator/prometheus", null).status()).isEqualTo(404);
    }

    @Test
    @DisplayName("les mesures du plan sont publiées")
    void business_metrics_are_exposed() {
        String id = submitted(Tokens.camille(), "Figurine");
        publishVerdict("article-screened.approved.v1", id, 1);
        awaitStatus(id, "ONLINE");

        await().atMost(WAIT).untilAsserted(() -> {
            String metrics = new String(management("/actuator/prometheus").bytes(), StandardCharsets.UTF_8);
            assertThat(metrics)
                    .contains("collector_articles_submitted_total")
                    .containsPattern("collector_articles_decided_total\\{by=\"screening\",status=\"ONLINE\"\\} [1-9]")
                    .contains("collector_articles_decided_total{by=\"admin\",status=\"REJECTED\"}")
                    .contains("collector_screening_delay_seconds_bucket")
                    .contains("collector_outbox_pending")
                    .contains("http_server_requests_seconds_bucket");
        });
    }

    @Test
    @DisplayName("l'identifiant de corrélation est repris dans la réponse, le journal et l'événement")
    void correlation_id_follows_the_request(CapturedOutput output) {
        declareModerationQueue();

        Reply refused = send(request("/api/other", null).header("X-Correlation-Id", "trace-refused"));
        assertThat(refused.header("X-Correlation-Id")).isEqualTo("trace-refused");
        assertThat(output.getOut()).contains("\"correlationId\":\"trace-refused\"");

        String id = submitted(Tokens.camille(), "Figurine");
        Message event = rabbit.receive(MODERATION_QUEUE, WAIT.toMillis());
        assertThat(event).as(id).isNotNull();
        assertThat(event.getMessageProperties().getCorrelationId()).hasSize(36);
    }

    @Test
    @DisplayName("une lecture réussie ne laisse pas de ligne dans le journal")
    void successful_reads_are_not_logged(CapturedOutput output) {
        Reply reply = send(request("/api/categories", null).header("X-Correlation-Id", "trace-read"));

        assertThat(reply.status()).isEqualTo(200);
        assertThat(reply.header("X-Correlation-Id")).isEqualTo("trace-read");
        assertThat(output.getOut()).doesNotContain("trace-read");
    }

    @Test
    @DisplayName("les journaux ne contiennent ni jeton, ni titre, ni description")
    void logs_hold_no_token_title_or_description(CapturedOutput output) {
        String token = Tokens.camille();
        String input = """
                {"title": "Titre-secret", "description": "Description-secrete", "categoryCode": "FIGURINE",
                 "price": 80, "shippingCost": 0}""";

        String id = submit(token, input, twoPhotos()).json().get("id").asString();
        // Le temps de quelques envois sans file de contrôle, puis d'un verdict.
        await().pollDelay(Duration.ofSeconds(2)).until(() -> true);
        publishVerdict("article-screened.rejected.v1", id, 1);
        awaitStatus(id, "REJECTED");

        assertThat(output.getOut()).contains(id).doesNotContain(token, "Titre-secret", "Description-secrete");
    }

    @Test
    @DisplayName("un identifiant de corrélation inutilisable est remplacé")
    void unusable_correlation_id_is_replaced() {
        Reply reply = send(request("/api/categories", null).header("X-Correlation-Id", "x".repeat(65)));

        assertThat(reply.header("X-Correlation-Id")).hasSize(36);
    }

    @Test
    @DisplayName("ce qui n'est pas listé est refusé, en problem+json et sans trace")
    void unlisted_routes_are_denied() {
        assertThat(get("/api/other", null).status()).isEqualTo(401);
        assertThat(get("/api/other", Tokens.admin()).status()).isEqualTo(403);

        Reply unsupported = postJson("/api/articles", Tokens.camille(), "{}");
        assertThat(unsupported.status()).isEqualTo(415);
        assertThat(unsupported.json().get("code").asString()).isEqualTo("UNSUPPORTED_MEDIA_TYPE");
    }

    @Test
    @DisplayName("une erreur non prévue répond 500 sans détail interne")
    void unexpected_failure_hides_its_cause() {
        jdbc.sql("alter table category rename to category_away").update();
        try {
            Reply reply = get("/api/categories", null);

            assertThat(reply.status()).isEqualTo(500);
            assertThat(reply.json().get("code").asString()).isEqualTo("INTERNAL_ERROR");
            assertThat(new String(reply.bytes(), StandardCharsets.UTF_8)).doesNotContain("category", "Exception");
        } finally {
            jdbc.sql("alter table category_away rename to category").update();
        }
    }
}
