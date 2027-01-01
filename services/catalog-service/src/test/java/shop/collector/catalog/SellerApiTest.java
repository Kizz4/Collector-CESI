package shop.collector.catalog;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import shop.collector.catalog.support.Images;
import shop.collector.catalog.support.IntegrationTest;
import shop.collector.catalog.support.Tokens;
import tools.jackson.databind.JsonNode;

/** US4, suivre et corriger ses articles. */
class SellerApiTest extends IntegrationTest {

    private String rejected() {
        String id = submitted(Tokens.camille(), "Figurine");
        publishVerdict("article-screened.rejected.v1", id, 1);
        awaitStatus(id, "REJECTED");
        return id;
    }

    private Reply correct(String id, String token, String title) {
        return sendForm("PUT", "/api/me/articles/" + id, token, article(title, "70"),
                List.of(Images.jpeg(30, 30), Images.jpeg(30, 30), Images.jpeg(30, 30)));
    }

    @Test
    @DisplayName("US4.1 le vendeur voit ses articles, du plus récent au plus ancien, avec état et motif")
    void seller_sees_own_articles() {
        String older = rejected();
        String newer = submitted(Tokens.camille(), "Poster");
        submitted(Tokens.lou(), "Article de Lou");

        JsonNode mine = get("/api/me/articles", Tokens.camille()).json();

        assertThat(mine).hasSize(2);
        assertThat(mine.get(0).get("id").asString()).isEqualTo(newer);
        assertThat(mine.get(1).get("id").asString()).isEqualTo(older);
        assertThat(mine.get(1).get("status").asString()).isEqualTo("REJECTED");
        assertThat(mine.get(1).get("reasons").get(0).asString()).isEqualTo("PHONE_FOUND");
    }

    @Test
    @DisplayName("US4.2 la correction repart en contrôle : révision 2, photos remplacées, nouvel événement")
    void rejected_article_is_corrected() {
        String id = rejected();

        Reply reply = correct(id, Tokens.camille(), "Figurine corrigée");

        assertThat(reply.status()).isEqualTo(200);
        assertThat(reply.json().get("status").asString()).isEqualTo("PENDING_SCREENING");
        assertThat(reply.json().get("revision").asInt()).isEqualTo(2);
        assertThat(reply.json().get("title").asString()).isEqualTo("Figurine corrigée");
        assertThat(reply.json().get("reasons")).isEmpty();
        assertThat(reply.json().get("photoUrls")).hasSize(3);
        assertThat(count("photo")).isEqualTo(3);
        assertThat(jdbc.sql("select payload from outbox_event order by created_at").query(String.class).list())
                .hasSize(2)
                .last().asString().contains("\"revision\":2", "Figurine corrigée");

        publishVerdict("article-screened.approved.v1", id, 2);
        awaitStatus(id, "ONLINE");
    }

    @Test
    @DisplayName("US4.2 un article qui n'est pas refusé ne se corrige pas : 409")
    void only_rejected_articles_are_corrected() {
        String pending = submitted(Tokens.camille(), "Figurine");

        Reply reply = correct(pending, Tokens.camille(), "Autre titre");

        assertThat(reply.status()).isEqualTo(409);
        assertThat(reply.json().get("code").asString()).isEqualTo("ARTICLE_NOT_REJECTED");
        assertThat(count("photo")).isEqualTo(2);
    }

    @Test
    @DisplayName("US4.2 une correction invalide ne change rien")
    void invalid_correction_changes_nothing() {
        String id = rejected();

        Reply reply = sendForm("PUT", "/api/me/articles/" + id, Tokens.camille(), "{}", List.of());

        assertThat(reply.status()).isEqualTo(400);
        assertThat(statusOf(id)).isEqualTo("REJECTED");
    }

    @Test
    @DisplayName("US4.3 un autre vendeur ne voit pas le suivi et ne modifie pas : 403")
    void another_seller_is_refused() {
        String id = rejected();

        Reply see = get("/api/me/articles/" + id, Tokens.lou());
        Reply change = correct(id, Tokens.lou(), "Volé");

        assertThat(see.status()).isEqualTo(403);
        assertThat(see.json().get("code").asString()).isEqualTo("NOT_ARTICLE_OWNER");
        assertThat(change.status()).isEqualTo(403);
        assertThat(get("/api/me/articles", Tokens.lou()).json()).isEmpty();
        assertThat(statusOf(id)).isEqualTo("REJECTED");
    }

    @Test
    @DisplayName("US4.3 article inconnu : 404 ; acheteur : 403 ; anonyme : 401")
    void unknown_article_and_other_roles() {
        String unknown = "/api/me/articles/11111111-2222-3333-4444-555555555555";

        assertThat(get(unknown, Tokens.camille()).status()).isEqualTo(404);
        assertThat(correct("11111111-2222-3333-4444-555555555555", Tokens.camille(), "x").status()).isEqualTo(404);
        assertThat(get("/api/me/articles", Tokens.sacha()).status()).isEqualTo(403);
        assertThat(get("/api/me/articles", null).status()).isEqualTo(401);
    }
}
