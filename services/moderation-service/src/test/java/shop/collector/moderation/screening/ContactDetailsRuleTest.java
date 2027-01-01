package shop.collector.moderation.screening;

import static org.assertj.core.api.Assertions.assertThat;
import static shop.collector.moderation.screening.ReasonCode.EMAIL_FOUND;
import static shop.collector.moderation.screening.ReasonCode.PHONE_FOUND;

import java.math.BigDecimal;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import shop.collector.moderation.events.ArticleSubmitted;

@DisplayName("US2.1 : coordonnées dans le titre ou la description")
class ContactDetailsRuleTest {

    private final ContactDetailsRule rule = new ContactDetailsRule();

    @ParameterizedTest
    @ValueSource(strings = {
        "0612345678",
        "06 12 34 56 78",
        "06.12.34.56.78",
        "06-12-34-56-78",
        "06 - 12 - 34 - 56 - 78",
        "06.12-34 56.78",
        "06\u00a012\u00a034\u00a056\u00a078",
        "01 23 45 67 89",
        "09 87 65 43 21",
        "+33612345678",
        "+33 6 12 34 56 78",
        "+33.6.12.34.56.78",
        "+33-6-12-34-56-78",
        "+33 (0)6 12 34 56 78",
        "0033 6 12 34 56 78",
        "+32 470 12 34 56",
        "+41 79 123 45 67",
        "+44 20 7946 0958",
        "+1 (555) 123-4567",
        "+1-555-123-4567",
        "Appelez-moi au 06 12 34 56 78 après 18 h.",
        "Tel:0612345678.",
        "(06 12 34 56 78)",
    })
    void should_find_a_phone_number(String text) {
        assertThat(screen("Figurine", text)).containsExactly(PHONE_FOUND);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "camille@mail.fr",
        "Écrivez-moi à camille.durand+vente@exemple.co.uk, je réponds vite.",
        "CAMILLE_75@MAIL.COM",
        "contact: jérôme@société.fr.",
        "(lou-martin@mail-pro.example)",
    })
    void should_find_an_email(String text) {
        assertThat(screen("Figurine", text)).containsExactly(EMAIL_FOUND);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "Série produite de 1977-1983, boîte d'origine.",
        "Collection 1977 - 1983 - 2005",
        "Éditée en 1999.",
        "Vendu 1 250,00 € au lieu de 2 000 €.",
        "Prix : 12500 EUR, frais de port 15.90",
        "Taille 42, 42.5 ou 43 1/3 (US 9)",
        "Poster 60 x 80 cm, tirage 250/1000",
        "Référence 123456",
        "Référence 045678 et 012345",
        "Réf. AB-0042-XY",
        "Numéro de série SN0612345678",
        "Numéro de série 0612345678901",
        "Numéro de série 00123456789",
        "Code-barres 3 700123 456789",
        "Modèle LEGO 75192, année 2017",
        "Plus de 1000 pièces, +5 % de port",
        "Rendez-vous @ la convention, voir @camille",
        "Lot à 3@10 euros",
        "",
    })
    void should_ignore_numbers_that_are_not_contact_details(String text) {
        assertThat(screen("Figurine", text)).isEmpty();
    }

    @Test
    void should_search_the_title_too() {
        assertThat(screen("Figurine 06 12 34 56 78", "camille@mail.fr"))
                .containsExactlyInAnyOrder(EMAIL_FOUND, PHONE_FOUND);
    }

    @Test
    void should_not_join_digits_of_title_and_description() {
        assertThat(screen("Lot 06 12 34", "56 78 pièces")).isEmpty();
    }

    /** 5000 caractères, la limite du catalogue : ce texte a déjà arrêté le service (docs/remediation/security-audit.md). */
    @Test
    void should_survive_a_domain_made_of_thousands_of_dots() {
        assertThat(screen("Figurine", "x@" + "a.".repeat(2499))).isEmpty();
    }

    private Set<ReasonCode> screen(String title, String description) {
        return rule.screen(new ArticleSubmitted(UUID.randomUUID(), 1, title, description, "FIGURINE", BigDecimal.TEN));
    }
}
