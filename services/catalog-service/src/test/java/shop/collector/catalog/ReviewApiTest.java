package shop.collector.catalog;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import shop.collector.catalog.support.IntegrationTest;
import shop.collector.catalog.support.Tokens;
import tools.jackson.databind.JsonNode;

/** US3, trancher un cas douteux. */
class ReviewApiTest extends IntegrationTest {

    private static final String LIST = "/api/admin/articles/needs-review";

    private String inReview(String title) {
        String id = submitted(Tokens.camille(), title);
        publishVerdict("article-screened.needs-review.v1", id, 1);
        awaitStatus(id, "NEEDS_REVIEW");
        return id;
    }

    private static String decisionPath(String id) {
        return "/api/admin/articles/" + id + "/decision";
    }

    @Test
    @DisplayName("US3.1 la liste ne montre que les articles à vérifier, du plus ancien au plus récent, avec la raison")
    void admin_sees_only_articles_to_review() {
        String older = inReview("Premier");
        submitted(Tokens.camille(), "En contrôle");
        String newer = inReview("Second");

        JsonNode list = get(LIST, Tokens.admin()).json();

        assertThat(list).hasSize(2);
        assertThat(list.get(0).get("id").asString()).isEqualTo(older);
        assertThat(list.get(1).get("id").asString()).isEqualTo(newer);
        assertThat(list.get(0).get("reasons").get(0).asString()).isEqualTo("PRICE_ABOVE_CEILING");
        assertThat(list.get(0).get("sellerName").asString()).isEqualTo("camille");
    }

    @Test
    @DisplayName("US3.2 l'admin accepte : en ligne")
    void admin_approves() {
        String id = inReview("Figurine");

        Reply reply = postJson(decisionPath(id), Tokens.admin(), "{\"outcome\": \"APPROVE\"}");

        assertThat(reply.status()).isEqualTo(200);
        assertThat(reply.json().get("status").asString()).isEqualTo("ONLINE");
        assertThat(reply.json().has("publishedAt")).isTrue();
        assertThat(get("/api/articles/" + id, null).status()).isEqualTo(200);
    }

    @Test
    @DisplayName("US3.2 l'admin refuse avec un motif : refusé, et le vendeur le voit")
    void admin_rejects_with_a_comment() {
        String id = inReview("Figurine");

        Reply reply = postJson(decisionPath(id), Tokens.admin(),
                "{\"outcome\": \"REJECT\", \"comment\": \"Prix trop élevé\"}");

        assertThat(reply.json().get("status").asString()).isEqualTo("REJECTED");
        JsonNode mine = get("/api/me/articles/" + id, Tokens.camille()).json();
        assertThat(mine.get("reviewComment").asString()).isEqualTo("Prix trop élevé");
        assertThat(jdbc.sql("select reviewed_by from article").query(String.class).single())
                .isEqualTo("id-admin-collector");
    }

    @ParameterizedTest(name = "US3.2 décision refusée : {0}")
    @CsvSource(delimiter = '|', value = {
        "{\"outcome\": \"REJECT\"} | comment | REQUIRED",
        "{\"outcome\": \"REJECT\", \"comment\": \"non\"} | comment | TOO_SHORT",
        "{\"comment\": \"Trop cher\"} | outcome | REQUIRED",
        "{\"outcome\": \"MAYBE\"} | body | INVALID",
        "{\"outcome\": \"APPROVE\", \"status\": \"ONLINE\"} | body | INVALID"
    })
    void invalid_decision_is_refused(String body, String field, String code) {
        String id = inReview("Figurine");

        Reply reply = postJson(decisionPath(id), Tokens.admin(), body);

        assertThat(reply.status()).isEqualTo(400);
        assertThat(reply.json().get("errors").get(0).get("field").asString()).isEqualTo(field);
        assertThat(reply.json().get("errors").get(0).get("code").asString()).isEqualTo(code);
        assertThat(statusOf(id)).isEqualTo("NEEDS_REVIEW");
    }

    @Test
    @DisplayName("US3.2 deux décisions en même temps : une passe, l'autre reçoit 409")
    void concurrent_decisions_conflict() {
        String id = inReview("Figurine");

        List<Integer> statuses = List.of("{\"outcome\": \"APPROVE\"}",
                        "{\"outcome\": \"REJECT\", \"comment\": \"Trop cher\"}")
                .stream()
                .map(body -> CompletableFuture.supplyAsync(
                        () -> postJson(decisionPath(id), Tokens.admin(), body).status()))
                .toList()
                .stream()
                .map(CompletableFuture::join)
                .toList();

        assertThat(statuses).containsExactlyInAnyOrder(200, 409);
    }

    @Test
    @DisplayName("US3.2 article inconnu : 404 ; article pas à vérifier : 409")
    void decision_needs_an_article_in_review() {
        String pending = submitted(Tokens.camille(), "Figurine");

        assertThat(postJson(decisionPath("11111111-2222-3333-4444-555555555555"), Tokens.admin(),
                "{\"outcome\": \"APPROVE\"}").status()).isEqualTo(404);
        Reply conflict = postJson(decisionPath(pending), Tokens.admin(), "{\"outcome\": \"APPROVE\"}");
        assertThat(conflict.status()).isEqualTo(409);
        assertThat(conflict.json().get("code").asString()).isEqualTo("ARTICLE_NOT_IN_REVIEW");
    }

    @Test
    @DisplayName("US3.3 un vendeur ou un acheteur ne voit pas la liste et ne tranche pas")
    void seller_and_buyer_are_refused() {
        String id = inReview("Figurine");

        for (String token : List.of(Tokens.camille(), Tokens.sacha())) {
            assertThat(get(LIST, token).status()).isEqualTo(403);
            assertThat(postJson(decisionPath(id), token, "{\"outcome\": \"APPROVE\"}").status()).isEqualTo(403);
        }
        assertThat(get(LIST, null).status()).isEqualTo(401);
        assertThat(statusOf(id)).isEqualTo("NEEDS_REVIEW");
    }

    private String online(String title) {
        String id = submitted(Tokens.camille(), title);
        publishVerdict("article-screened.approved.v1", id, 1);
        awaitStatus(id, "ONLINE");
        return id;
    }

    private static String withdrawalPath(String id) {
        return "/api/admin/articles/" + id + "/withdrawal";
    }

    @Test
    @DisplayName("US3.4 l'admin retire un article en ligne : fiche et photo introuvables, le vendeur voit le motif")
    void admin_withdraws_an_online_article() {
        String id = online("Figurine");
        String photo = get("/api/articles/" + id, null).json().get("photoUrls").get(0).asString();

        Reply reply = postJson(withdrawalPath(id), Tokens.admin(), "{\"comment\": \"Contrefaçon signalée\"}");

        assertThat(reply.status()).isEqualTo(200);
        assertThat(reply.json().get("status").asString()).isEqualTo("REJECTED");
        assertThat(reply.json().get("sellerName").asString()).isEqualTo("camille");
        assertThat(reply.json().has("publishedAt")).isFalse();
        assertThat(get("/api/articles/" + id, null).status()).isEqualTo(404);
        assertThat(get(photo, null).status()).isEqualTo(404);
        assertThat(get("/api/articles", null).json().get("totalItems").asInt()).isZero();
        JsonNode mine = get("/api/me/articles/" + id, Tokens.camille()).json();
        assertThat(mine.get("reviewComment").asString()).isEqualTo("Contrefaçon signalée");
    }

    @ParameterizedTest(name = "US3.4 retrait refusé : {0}")
    @CsvSource(delimiter = '|', value = {
        "{} | comment | REQUIRED",
        "{\"comment\": \"  \"} | comment | REQUIRED",
        "{\"comment\": \"faux\"} | comment | TOO_SHORT",
        "{\"comment\": \"Contrefaçon\", \"outcome\": \"REJECT\"} | body | INVALID"
    })
    void invalid_withdrawal_is_refused(String body, String field, String code) {
        String id = online("Figurine");

        Reply reply = postJson(withdrawalPath(id), Tokens.admin(), body);

        assertThat(reply.status()).isEqualTo(400);
        assertThat(reply.json().get("errors").get(0).get("field").asString()).isEqualTo(field);
        assertThat(reply.json().get("errors").get(0).get("code").asString()).isEqualTo(code);
        assertThat(statusOf(id)).isEqualTo("ONLINE");
    }

    @Test
    @DisplayName("US3.4 article inconnu : 404 ; article pas en ligne : 409")
    void withdrawal_needs_an_online_article() {
        String pending = submitted(Tokens.camille(), "Figurine");
        String body = "{\"comment\": \"Contrefaçon signalée\"}";

        assertThat(postJson(withdrawalPath("11111111-2222-3333-4444-555555555555"), Tokens.admin(), body).status())
                .isEqualTo(404);
        Reply conflict = postJson(withdrawalPath(pending), Tokens.admin(), body);
        assertThat(conflict.status()).isEqualTo(409);
        assertThat(conflict.json().get("code").asString()).isEqualTo("ARTICLE_NOT_ONLINE");
    }

    @Test
    @DisplayName("US3.4 un vendeur, un acheteur ou un anonyme ne retire rien")
    void only_the_admin_withdraws() {
        String id = online("Figurine");
        String body = "{\"comment\": \"Contrefaçon signalée\"}";

        assertThat(postJson(withdrawalPath(id), Tokens.camille(), body).status()).isEqualTo(403);
        assertThat(postJson(withdrawalPath(id), Tokens.sacha(), body).status()).isEqualTo(403);
        assertThat(postJson(withdrawalPath(id), null, body).status()).isEqualTo(401);
        assertThat(statusOf(id)).isEqualTo("ONLINE");
    }
}
