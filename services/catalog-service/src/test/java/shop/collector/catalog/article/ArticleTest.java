package shop.collector.catalog.article;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import shop.collector.catalog.errors.ApiException;

/** Les changements d'état d'un article, sans Spring ni base. */
class ArticleTest {

    private static final Instant NOW = Instant.parse("2027-01-04T09:00:00Z");
    private static final ArticleDetails DETAILS = new ArticleDetails(
            "Figurine", "Une description", "FIGURINE", new BigDecimal("80.00"), BigDecimal.ZERO);

    private static Article submitted() {
        return Article.submit("camille-id", "camille", DETAILS, NOW);
    }

    private static Article inState(Verdict verdict, ReasonCode... reasons) {
        Article article = submitted();
        article.applyVerdict(1, verdict, List.of(reasons), NOW);
        return article;
    }

    @Test
    @DisplayName("US1.1 un article déposé est « en contrôle », révision 1")
    void submitted_article_waits_for_screening() {
        Article article = submitted();

        assertThat(article.status()).isEqualTo(ArticleStatus.PENDING_SCREENING);
        assertThat(article.revision()).isEqualTo(1);
        assertThat(article.publishedAt()).isNull();
    }

    @ParameterizedTest(name = "US2 verdict {0} : {1}")
    @CsvSource({"APPROVED, ONLINE", "REJECTED, REJECTED", "NEEDS_REVIEW, NEEDS_REVIEW"})
    void verdict_moves_the_article(Verdict verdict, ArticleStatus expected) {
        Article article = submitted();

        assertThat(article.applyVerdict(1, verdict, List.of(), NOW)).isTrue();

        assertThat(article.status()).isEqualTo(expected);
        assertThat(article.publishedAt() != null).isEqualTo(expected == ArticleStatus.ONLINE);
    }

    @ParameterizedTest(name = "US2 un verdict sur la révision {0} est ignoré")
    @CsvSource({"0", "2"})
    void verdict_on_another_revision_is_ignored(int revision) {
        Article article = submitted();

        assertThat(article.applyVerdict(revision, Verdict.APPROVED, List.of(), NOW)).isFalse();
        assertThat(article.status()).isEqualTo(ArticleStatus.PENDING_SCREENING);
    }

    @Test
    @DisplayName("US2 un verdict rejoué ne change rien")
    void replayed_verdict_is_ignored() {
        Article article = inState(Verdict.APPROVED);

        assertThat(article.applyVerdict(1, Verdict.REJECTED, List.of(ReasonCode.EMAIL_FOUND), NOW)).isFalse();
        assertThat(article.status()).isEqualTo(ArticleStatus.ONLINE);
        assertThat(article.reasons()).isEmpty();
    }

    @Test
    @DisplayName("US3.2 l'admin accepte : en ligne")
    void admin_approves() {
        Article article = inState(Verdict.NEEDS_REVIEW, ReasonCode.PRICE_ABOVE_CEILING);

        article.decide(AdminOutcome.APPROVE, null, "admin-id", NOW);

        assertThat(article.status()).isEqualTo(ArticleStatus.ONLINE);
        assertThat(article.publishedAt()).isEqualTo(NOW);
        assertThat(article.reviewedBy()).isEqualTo("admin-id");
    }

    @Test
    @DisplayName("US3.2 l'admin refuse : le motif est obligatoire")
    void admin_rejects_with_a_comment() {
        Article article = inState(Verdict.NEEDS_REVIEW, ReasonCode.PRICE_ABOVE_CEILING);

        assertThatThrownBy(() -> article.decide(AdminOutcome.REJECT, " ", "admin-id", NOW))
                .isInstanceOf(IllegalArgumentException.class);
        article.decide(AdminOutcome.REJECT, "Prix trop élevé", "admin-id", NOW);

        assertThat(article.status()).isEqualTo(ArticleStatus.REJECTED);
        assertThat(article.reviewComment()).isEqualTo("Prix trop élevé");
        assertThat(article.reviewedAt()).isEqualTo(NOW);
    }

    @ParameterizedTest(name = "US3.2 pas de décision sur un article {0}")
    @CsvSource({"APPROVED", "REJECTED"})
    void decision_needs_an_article_in_review(Verdict verdict) {
        Article article = inState(verdict, ReasonCode.EMAIL_FOUND);

        assertThatThrownBy(() -> article.decide(AdminOutcome.APPROVE, null, "admin-id", NOW))
                .isInstanceOf(ApiException.class)
                .extracting("code").isEqualTo("ARTICLE_NOT_IN_REVIEW");
    }

    @Test
    @DisplayName("US4.2 la correction repart en contrôle, sans raisons ni commentaire")
    void correction_sends_back_to_screening() {
        Article article = inState(Verdict.NEEDS_REVIEW, ReasonCode.PRICE_ABOVE_CEILING);
        article.decide(AdminOutcome.REJECT, "Prix trop élevé", "admin-id", NOW);

        article.correct("camille-id", DETAILS, NOW.plusSeconds(60));

        assertThat(article.status()).isEqualTo(ArticleStatus.PENDING_SCREENING);
        assertThat(article.revision()).isEqualTo(2);
        assertThat(article.reasons()).isEmpty();
        assertThat(article.reviewComment()).isNull();
        assertThat(article.submittedAt()).isEqualTo(NOW.plusSeconds(60));
    }

    @Test
    @DisplayName("US4.2 seul un article refusé se corrige")
    void only_a_rejected_article_is_corrected() {
        Article article = inState(Verdict.APPROVED);

        assertThatThrownBy(() -> article.correct("camille-id", DETAILS, NOW))
                .extracting("code").isEqualTo("ARTICLE_NOT_REJECTED");
    }

    @Test
    @DisplayName("US4.3 un autre vendeur ne corrige pas l'article")
    void another_seller_is_refused() {
        Article article = inState(Verdict.REJECTED, ReasonCode.EMAIL_FOUND);

        assertThatThrownBy(() -> article.correct("lou-id", DETAILS, NOW))
                .extracting("code").isEqualTo("NOT_ARTICLE_OWNER");
        assertThat(article.revision()).isEqualTo(1);
    }

    @Test
    @DisplayName("US3.4 l'admin retire un article en ligne : refusé, avec le motif, plus en vitrine")
    void admin_withdraws_an_online_article() {
        Article article = inState(Verdict.APPROVED);
        Instant later = NOW.plusSeconds(60);

        article.withdraw("Contrefaçon signalée", "admin-id", later);

        assertThat(article.status()).isEqualTo(ArticleStatus.REJECTED);
        assertThat(article.publishedAt()).isNull();
        assertThat(article.reviewComment()).isEqualTo("Contrefaçon signalée");
        assertThat(article.reviewedBy()).isEqualTo("admin-id");
        assertThat(article.reviewedAt()).isEqualTo(later);
    }

    @Test
    @DisplayName("US3.4 le doute levé par l'admin n'est pas montré comme raison du retrait")
    void withdrawal_forgets_the_earlier_doubt() {
        Article article = inState(Verdict.NEEDS_REVIEW, ReasonCode.PRICE_ABOVE_CEILING);
        article.decide(AdminOutcome.APPROVE, null, "admin-id", NOW);

        article.withdraw("Contrefaçon signalée", "admin-id", NOW);

        assertThat(article.reasons()).isEmpty();
    }

    @Test
    @DisplayName("US3.4 pas de retrait sans motif")
    void withdrawal_needs_a_comment() {
        Article article = inState(Verdict.APPROVED);

        assertThatThrownBy(() -> article.withdraw(" ", "admin-id", NOW))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(article.status()).isEqualTo(ArticleStatus.ONLINE);
        assertThat(article.publishedAt()).isEqualTo(NOW);
    }

    @ParameterizedTest(name = "US3.4 pas de retrait d'un article après le verdict {0}")
    @CsvSource({"REJECTED", "NEEDS_REVIEW"})
    void only_an_online_article_is_withdrawn(Verdict verdict) {
        Article article = inState(verdict, ReasonCode.EMAIL_FOUND);

        assertThatThrownBy(() -> article.withdraw("Contrefaçon signalée", "admin-id", NOW))
                .extracting("code").isEqualTo("ARTICLE_NOT_ONLINE");
    }
}
