package shop.collector.catalog;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import shop.collector.catalog.support.IntegrationTest;
import shop.collector.catalog.support.Tokens;
import tools.jackson.databind.JsonNode;

/** US5, consulter le catalogue sans compte. */
class CatalogueApiTest extends IntegrationTest {

    private String online(String title) {
        String id = submitted(Tokens.camille(), title);
        publishVerdict("article-screened.approved.v1", id, 1);
        awaitStatus(id, "ONLINE");
        return id;
    }

    @Test
    @DisplayName("US5.1 le catalogue ne montre que les articles en ligne, du plus récent au plus ancien")
    void visitor_sees_only_online_articles() {
        String older = online("Ancien");
        submitted(Tokens.camille(), "En contrôle");
        String newer = online("Récent");

        JsonNode page = get("/api/articles", null).json();

        assertThat(page.get("totalItems").asInt()).isEqualTo(2);
        assertThat(page.get("page").asInt()).isZero();
        assertThat(page.get("size").asInt()).isEqualTo(12);
        assertThat(page.get("items").get(0).get("id").asString()).isEqualTo(newer);
        assertThat(page.get("items").get(1).get("id").asString()).isEqualTo(older);
        assertThat(page.get("items").get(0).get("coverPhotoUrl").asString())
                .startsWith("/api/articles/" + newer + "/photos/");
    }

    @Test
    @DisplayName("US5.1 pagination et filtre par catégorie")
    void catalogue_is_paged_and_filtered() {
        online("Premier");
        online("Deuxième");
        online("Troisième");

        JsonNode second = get("/api/articles?page=1&size=2&category=FIGURINE", null).json();

        assertThat(second.get("items")).hasSize(1);
        assertThat(second.get("totalPages").asInt()).isEqualTo(2);
        assertThat(get("/api/articles?category=POSTER", null).json().get("items")).isEmpty();
    }

    @ParameterizedTest(name = "US5.1 paramètre refusé : {0}")
    @CsvSource({
        "page=-1, page, OUT_OF_RANGE",
        "size=0, size, OUT_OF_RANGE",
        "size=51, size, OUT_OF_RANGE",
        "page=abc, page, INVALID",
        "category=AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA, category, TOO_LONG"
    })
    void invalid_parameters_are_refused(String query, String field, String code) {
        Reply reply = get("/api/articles?" + query, null);

        assertThat(reply.status()).isEqualTo(400);
        assertThat(reply.json().get("errors").get(0).get("field").asString()).isEqualTo(field);
        assertThat(reply.json().get("errors").get(0).get("code").asString()).isEqualTo(code);
    }

    @Test
    @DisplayName("US5.1 les catégories sont triées par libellé")
    void categories_are_sorted() {
        JsonNode categories = get("/api/categories", null).json();

        assertThat(categories).extracting(category -> category.get("code").asString())
                .containsExactly("SNEAKERS", "VIDEOTAPE", "FIGURINE", "POSTER");
    }

    @Test
    @DisplayName("US5.2 la fiche montre photos, description, prix et frais de port")
    void visitor_opens_an_online_article() {
        String id = online("Figurine");

        Reply reply = get("/api/articles/" + id, null);

        JsonNode article = reply.json();
        assertThat(article.get("description").asString()).startsWith("Figurine de 1978");
        assertThat(article.get("price").asDouble()).isEqualTo(80.0);
        assertThat(article.get("shippingCost").asDouble()).isZero();
        assertThat(article.get("sellerName").asString()).isEqualTo("camille");
        assertThat(article.get("photoUrls")).hasSize(2);
        Reply photo = get(article.get("photoUrls").get(0).asString(), null);
        assertThat(photo.status()).isEqualTo(200);
        assertThat(photo.header("Content-Type")).isEqualTo("image/jpeg");
        assertThat(photo.header("Cache-Control")).contains("public", "max-age=86400", "immutable");
        assertThat(photo.header("X-Content-Type-Options")).isEqualTo("nosniff");
        assertThat(photo.bytes()).startsWith((byte) 0xFF, (byte) 0xD8);
    }

    @ParameterizedTest(name = "US5.3 {0} : « introuvable »")
    @CsvSource({"11111111-2222-3333-4444-555555555555", "not-an-id"})
    void unknown_article_is_not_found(String id) {
        Reply reply = get("/api/articles/" + id, null);

        assertThat(reply.status()).isEqualTo(404);
        assertThat(reply.json().get("code").asString()).isEqualTo("ARTICLE_NOT_FOUND");
    }

    @Test
    @DisplayName("US5.3 un article hors ligne est introuvable, ses photos aussi sauf pour son vendeur et l'admin")
    void offline_article_and_photos_are_hidden() {
        String id = submitted(Tokens.camille(), "Figurine");
        String photo = get("/api/me/articles/" + id, Tokens.camille()).json().get("photoUrls").get(0).asString();

        assertThat(get("/api/articles/" + id, null).status()).isEqualTo(404);
        assertThat(get("/api/articles/" + id, Tokens.camille()).status()).isEqualTo(404);
        assertThat(get(photo, null).status()).isEqualTo(404);
        assertThat(get(photo, Tokens.sacha()).status()).isEqualTo(404);
        assertThat(get(photo, Tokens.lou()).status()).isEqualTo(404);
        for (String token : new String[] {Tokens.camille(), Tokens.admin()}) {
            Reply seen = get(photo, token);
            assertThat(seen.status()).isEqualTo(200);
            assertThat(seen.header("Cache-Control")).contains("private", "no-store");
        }
    }

    @Test
    @DisplayName("US5.3 la photo d'un autre article n'est pas servie sous cet article")
    void photo_of_another_article_is_not_found() {
        String first = online("Premier");
        String second = online("Deuxième");
        String otherPhoto = get("/api/articles/" + second, null).json().get("photoUrls").get(0).asString();

        assertThat(get(otherPhoto.replace(second, first), null).status()).isEqualTo(404);
    }
}
