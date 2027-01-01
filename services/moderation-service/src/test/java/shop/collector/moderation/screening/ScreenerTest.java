package shop.collector.moderation.screening;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.params.provider.Arguments.argumentSet;
import static shop.collector.moderation.screening.ReasonCode.CATEGORY_WITHOUT_CEILING;
import static shop.collector.moderation.screening.ReasonCode.DESCRIPTION_TOO_SHORT;
import static shop.collector.moderation.screening.ReasonCode.EMAIL_FOUND;
import static shop.collector.moderation.screening.ReasonCode.PHONE_FOUND;
import static shop.collector.moderation.screening.ReasonCode.PRICE_ABOVE_CEILING;
import static shop.collector.moderation.screening.Verdict.APPROVED;
import static shop.collector.moderation.screening.Verdict.NEEDS_REVIEW;
import static shop.collector.moderation.screening.Verdict.REJECTED;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.FieldSource;
import shop.collector.moderation.ModerationProperties;
import shop.collector.moderation.events.ArticleSubmitted;

class ScreenerTest {

    private static final String LONG_ENOUGH = "x".repeat(50);

    private static final ModerationProperties PROPERTIES = new ModerationProperties(
            Duration.ofSeconds(5),
            3,
            Map.of(
                    "FIGURINE", new BigDecimal("500"),
                    "SNEAKERS", new BigDecimal("800"),
                    "POSTER", new BigDecimal("300"),
                    "VIDEOTAPE", new BigDecimal("150")));

    private final Screener screener = new Screener(
            List.of(new ContactDetailsRule(), new DescriptionLengthRule(), new PriceCeilingRule(PROPERTIES)));

    static final List<Arguments> VERDICTS = List.of(
            argumentSet("US2.4 tout est respecté", LONG_ENOUGH, "FIGURINE", "80", APPROVED, List.of()),
            argumentSet("US2.1 email", LONG_ENOUGH + " camille@mail.fr", "FIGURINE", "80", REJECTED,
                    List.of(EMAIL_FOUND)),
            argumentSet("US2.1 téléphone", LONG_ENOUGH + " 06 12 34 56 78", "FIGURINE", "80", REJECTED,
                    List.of(PHONE_FOUND)),
            argumentSet("US2.2 description trop courte", "Courte", "FIGURINE", "80", REJECTED,
                    List.of(DESCRIPTION_TOO_SHORT)),
            argumentSet("US2.3 seul le prix dépasse", LONG_ENOUGH, "FIGURINE", "500.01", NEEDS_REVIEW,
                    List.of(PRICE_ABOVE_CEILING)),
            argumentSet("catégorie sans plafond", LONG_ENOUGH, "STAMP", "1", NEEDS_REVIEW,
                    List.of(CATEGORY_WITHOUT_CEILING)),
            argumentSet("un refus l'emporte sur un doute", "06 12 34 56 78", "POSTER", "999", REJECTED,
                    List.of(PHONE_FOUND, DESCRIPTION_TOO_SHORT, PRICE_ABOVE_CEILING)));

    @ParameterizedTest
    @FieldSource("VERDICTS")
    void should_give_the_verdict_with_every_reason(
            String description, String category, String price, Verdict verdict, List<ReasonCode> reasons) {
        ScreeningResult result = screener.screen(article(description, category, price));

        assertThat(result.verdict()).isEqualTo(verdict);
        assertThat(result.reasons()).containsExactlyElementsOf(reasons);
    }

    @DisplayName("US2.2 : moins de 50 caractères, espaces de bord retirés")
    @ParameterizedTest
    @CsvSource({"49, 0, true", "50, 0, false", "51, 0, false", "49, 5, true", "0, 60, true"})
    void should_require_fifty_characters(int letters, int spaces, boolean tooShort) {
        String description = " ".repeat(spaces) + "é".repeat(letters) + " ".repeat(spaces);

        assertThat(screener.screen(article(description, "FIGURINE", "80")).reasons().contains(DESCRIPTION_TOO_SHORT))
                .isEqualTo(tooShort);
    }

    @DisplayName("US2.3 : strictement au-dessus du plafond de la catégorie")
    @ParameterizedTest
    @CsvSource({
        "FIGURINE, 499.99, APPROVED", "FIGURINE, 500.00, APPROVED", "FIGURINE, 500.01, NEEDS_REVIEW",
        "SNEAKERS, 800, APPROVED", "SNEAKERS, 801, NEEDS_REVIEW",
        "POSTER, 300, APPROVED", "POSTER, 301, NEEDS_REVIEW",
        "VIDEOTAPE, 150, APPROVED", "VIDEOTAPE, 151, NEEDS_REVIEW"
    })
    void should_compare_the_price_with_the_ceiling(String category, String price, Verdict verdict) {
        assertThat(screener.screen(article(LONG_ENOUGH, category, price)).verdict()).isEqualTo(verdict);
    }

    private static ArticleSubmitted article(String description, String category, String price) {
        return new ArticleSubmitted(
                UUID.randomUUID(), 1, "Figurine Star Wars", description, category, new BigDecimal(price));
    }
}
