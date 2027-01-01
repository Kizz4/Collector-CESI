package shop.collector.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.awaitility.Awaitility.await;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.amqp.core.Message;
import shop.collector.catalog.support.Contracts;
import shop.collector.catalog.support.Images;
import shop.collector.catalog.support.IntegrationTest;
import shop.collector.catalog.support.Tokens;
import tools.jackson.databind.JsonNode;

/** US1, déposer un article. */
class SubmissionApiTest extends IntegrationTest {

    @ParameterizedTest(name = "US1.1 dépôt avec {0} photos et 0 € de port : « en contrôle »")
    @CsvSource({"2", "6"})
    void article_is_recorded_pending_screening(int photos) {
        Reply reply = submit(Tokens.camille(), article("Figurine", "80"),
                Collections.nCopies(photos, Images.jpeg(20, 20)));

        assertThat(reply.status()).isEqualTo(201);
        JsonNode created = reply.json();
        assertThat(reply.header("Location")).isEqualTo("/api/me/articles/" + created.get("id").asString());
        assertThat(created.get("status").asString()).isEqualTo("PENDING_SCREENING");
        assertThat(created.get("revision").asInt()).isEqualTo(1);
        assertThat(created.get("photoUrls")).hasSize(photos);
        assertThat(created.get("category").get("label").asString()).isEqualTo("Figurines");
        assertThat(created.has("publishedAt")).isFalse();
        assertThat(created.has("sellerName")).isFalse();
        assertThat(count("photo")).isEqualTo(photos);
    }

    @Test
    @DisplayName("US1.2 champs manquants : chaque erreur est indiquée")
    void every_missing_field_is_reported() {
        Reply reply = submit(Tokens.camille(), "{}", List.of());

        assertThat(reply.status()).isEqualTo(400);
        assertThat(reply.header("Content-Type")).startsWith("application/problem+json");
        assertThat(reply.json().get("code").asString()).isEqualTo("VALIDATION_FAILED");
        assertThat(errorsOf(reply)).containsExactlyInAnyOrder(
                tuple("title", "REQUIRED"), tuple("description", "REQUIRED"), tuple("categoryCode", "REQUIRED"),
                tuple("price", "REQUIRED"), tuple("shippingCost", "REQUIRED"), tuple("photos", "TOO_FEW_PHOTOS"));
        assertThat(count("article")).isZero();
    }

    @Test
    @DisplayName("US1.2 valeurs hors limites et fichiers refusés, ensemble")
    void invalid_values_and_files_are_reported_together() {
        String input = """
                {"title": "ab", "description": "%s", "categoryCode": "CAR", "price": 0, "shippingCost": 1.005}"""
                .formatted("x".repeat(5001));
        byte[] tooHeavy = new byte[5 * 1024 * 1024 + 1];

        Reply reply = submit(Tokens.camille(), input, List.of("pas une image".getBytes(), tooHeavy));

        assertThat(reply.status()).isEqualTo(400);
        assertThat(errorsOf(reply)).containsExactlyInAnyOrder(
                tuple("title", "TOO_SHORT"), tuple("description", "TOO_LONG"),
                tuple("categoryCode", "UNKNOWN_CATEGORY"), tuple("price", "OUT_OF_RANGE"),
                tuple("shippingCost", "OUT_OF_RANGE"), tuple("photos[0]", "NOT_AN_IMAGE"),
                tuple("photos[1]", "FILE_TOO_LARGE"));
        assertThat(count("article")).isZero();
        assertThat(count("outbox_event")).isZero();
    }

    @ParameterizedTest(name = "US1.2 {0} photos : refusé")
    @CsvSource({"1, TOO_FEW_PHOTOS", "7, TOO_MANY_PHOTOS"})
    void photo_count_is_checked(int photos, String code) {
        Reply reply = submit(Tokens.camille(), article("Figurine", "80"),
                Collections.nCopies(photos, Images.jpeg(20, 20)));

        assertThat(errorsOf(reply)).containsExactly(tuple("photos", code));
    }

    @ParameterizedTest(name = "US1.2 partie article illisible : {0}")
    @CsvSource(delimiter = '|', value = {
        "pas du JSON | INVALID",
        "{\"status\": \"ONLINE\"} | INVALID",
        "null | REQUIRED"
    })
    void unreadable_article_part_is_refused(String input, String code) {
        Reply reply = submit(Tokens.camille(), input, twoPhotos());

        assertThat(errorsOf(reply)).containsExactly(tuple("article", code));
        assertThat(count("article")).isZero();
    }

    @Test
    @DisplayName("US1.2 sans partie article ni photos")
    void empty_form_is_refused() {
        Reply reply = sendForm("POST", "/api/articles", Tokens.camille(), null, List.of());

        assertThat(errorsOf(reply))
                .containsExactlyInAnyOrder(tuple("article", "REQUIRED"), tuple("photos", "TOO_FEW_PHOTOS"));
    }

    @Test
    @DisplayName("US1.2 une requête de plus de 32 Mo est coupée : 413")
    void oversized_request_is_refused() {
        Reply reply = submit(Tokens.camille(), article("Figurine", "80"),
                Collections.nCopies(2, new byte[17 * 1024 * 1024]));

        assertThat(reply.status()).isEqualTo(413);
        assertThat(reply.json().get("code").asString()).isEqualTo("CONTENT_TOO_LARGE");
        assertThat(count("article")).isZero();
    }

    @Test
    @DisplayName("US1.3 sans connexion : 401, rien n'est enregistré")
    void anonymous_cannot_submit() {
        Reply reply = submit(null, article("Figurine", "80"), twoPhotos());

        assertThat(reply.status()).isEqualTo(401);
        assertThat(reply.header("WWW-Authenticate")).startsWith("Bearer");
        assertThat(reply.json().get("code").asString()).isEqualTo("UNAUTHENTICATED");
        assertThat(count("article")).isZero();
    }

    @Test
    @DisplayName("US1.3 sans le rôle vendeur : 403, rien n'est enregistré")
    void buyer_cannot_submit() {
        for (String token : List.of(Tokens.sacha(), Tokens.admin())) {
            Reply reply = submit(token, article("Figurine", "80"), twoPhotos());

            assertThat(reply.status()).isEqualTo(403);
            assertThat(reply.json().get("code").asString()).isEqualTo("FORBIDDEN");
        }
        assertThat(count("article")).isZero();
    }

    @Test
    @DisplayName("US1.3 jeton expiré, d'une autre clé, d'un autre émetteur ou pour un autre service : 401")
    void untrusted_tokens_are_refused() {
        List<String> tokens = List.of(Tokens.expired(), Tokens.signedByAnotherKey(),
                Tokens.fromAnotherIssuer(), Tokens.forAnotherService(), "not-a-token");
        for (String token : tokens) {
            assertThat(get("/api/me/articles", token).status()).isEqualTo(401);
        }
    }

    @Test
    @DisplayName("US1.4 contrôle jamais démarré : le dépôt est accepté, l'événement attend puis part")
    void submission_waits_for_the_screening_service() {
        String id = submitted(Tokens.camille(), "Figurine");

        // Aucune file ne reçoit l'événement : il reste dans l'outbox au lieu d'être perdu.
        await().during(Duration.ofSeconds(2)).atMost(Duration.ofSeconds(4)).until(
                () -> jdbc.sql("select count(*) from outbox_event where sent_at is null").query(Long.class).single() == 1);

        declareModerationQueue();
        Message message = rabbit.receive(MODERATION_QUEUE, WAIT.toMillis());

        assertThat(message).isNotNull();
        String body = new String(message.getBody(), java.nio.charset.StandardCharsets.UTF_8);
        Contracts.assertMatchesSchema(body, "article-submitted");
        JsonNode event = JSON.readTree(body);
        assertThat(event.get("payload").get("articleId").asString()).isEqualTo(id);
        assertThat(event.get("payload").get("revision").asInt()).isEqualTo(1);
        assertThat(event.get("payload").get("price").asDouble()).isEqualTo(80.0);
        assertThat(message.getMessageProperties().getMessageId()).isEqualTo(event.get("eventId").asString());
        assertThat(message.getMessageProperties().getType()).isEqualTo("ArticleSubmitted");
        assertThat(message.getMessageProperties().getCorrelationId())
                .isEqualTo(event.get("correlationId").asString());
        assertThat(message.getMessageProperties().getContentType()).isEqualTo("application/json");
        await().atMost(WAIT).until(
                () -> jdbc.sql("select count(*) from outbox_event where sent_at is null").query(Long.class).single() == 0);
    }

    private static List<org.assertj.core.groups.Tuple> errorsOf(Reply reply) {
        List<org.assertj.core.groups.Tuple> errors = new ArrayList<>();
        reply.json().get("errors")
                .forEach(error -> errors.add(tuple(error.get("field").asString(), error.get("code").asString())));
        return errors;
    }
}
