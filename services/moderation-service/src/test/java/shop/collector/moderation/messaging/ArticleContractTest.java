package shop.collector.moderation.messaging;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import shop.collector.moderation.events.ArticleScreened;
import shop.collector.moderation.events.ArticleSubmitted;
import shop.collector.moderation.events.MessageEnvelope;
import shop.collector.moderation.screening.ReasonCode;
import shop.collector.moderation.screening.ScreeningResult;
import shop.collector.moderation.screening.Verdict;
import tools.jackson.databind.json.JsonMapper;

class ArticleContractTest {

    @Test
    void should_read_the_official_submitted_example() {
        String example = Contracts.example("article-submitted");
        assertThat(Contracts.errors("article-submitted", example)).isEmpty();

        MessageEnvelope envelope = MessageEnvelope.read(example.getBytes(StandardCharsets.UTF_8));
        ArticleSubmitted article = envelope.articleSubmitted();

        assertThat(envelope.correlationId()).isEqualTo("9f2c4f0e-6f0b-4c38-9c55-0d6a5f0f7a11");
        assertThat(article.articleId()).hasToString("6d0c1a52-3b0e-4a57-9a53-2f7f1f5b8c10");
        assertThat(article.revision()).isEqualTo(1);
        assertThat(article.categoryCode()).isEqualTo("FIGURINE");
        assertThat(article.price()).isEqualByComparingTo(new BigDecimal("80"));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "article-screened.approved", "article-screened.rejected", "article-screened.needs-review"
    })
    void should_keep_the_official_screened_examples_valid(String name) {
        assertThat(Contracts.errors("article-screened", Contracts.example(name))).isEmpty();
    }

    @Test
    void should_produce_messages_that_follow_the_schema() {
        ArticleSubmitted article = MessageEnvelope.read(
                        Contracts.example("article-submitted").getBytes(StandardCharsets.UTF_8))
                .articleSubmitted();

        for (ScreeningResult result : List.of(
                new ScreeningResult(Verdict.APPROVED, List.of()),
                new ScreeningResult(Verdict.REJECTED, List.of(ReasonCode.EMAIL_FOUND, ReasonCode.PHONE_FOUND)),
                new ScreeningResult(Verdict.NEEDS_REVIEW, List.of(ReasonCode.CATEGORY_WITHOUT_CEILING)))) {
            String json = JsonMapper.shared().writeValueAsString(ArticleScreened.of(article, result, "abc"));

            assertThat(Contracts.errors("article-screened", json)).isEmpty();
        }
    }
}
