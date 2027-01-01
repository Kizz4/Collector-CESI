import java.math.BigDecimal;
import java.util.UUID;
import shop.collector.moderation.events.ArticleSubmitted;
import shop.collector.moderation.screening.ContactDetailsRule;

/** Temps du filtre de coordonnées sur des textes piégés de 5000 caractères, puis formes qui passent au travers. */
public class ScreeningProbe {

    private static final int MAX_DESCRIPTION = 5000;

    private static final String[] HOSTILE_PATTERNS = {
        "a", "a.", "a@", "a@a.", "a@a-", "@", "0", "0 ", "+1", "+1 ", "+1(", "+", "00", "0033", "06 12 34 56 7",
        "+33 (0)", "+1.-.", " ", "é.", "+ - . "};

    private static final String[] CONTACT_DETAILS = {
        "camille@mail.fr", "0612345678", "+33 6 12 34 56 78",
        "camille @ mail.fr", "camille(at)mail.fr", "camille arobase mail point fr", "camille＠mail.fr",
        "camille\u200b@mail.fr", "0612 345 678", "06/12/34/56/78", "06_12_34_56_78", "O6 12 34 56 78",
        "06\n12\n34\n56\n78", "06 - - 12 34 56 78", "０６１２３４５６７８", "zéro six douze trente-quatre",
        "insta : camille_vintage", "www.camille.fr", "t.me/camille"};

    public static void main(String[] args) {
        ContactDetailsRule rule = new ContactDetailsRule();
        // Sans cet échauffement, la première mesure compterait la compilation de Java.
        for (int round = 0; round < 200; round++) {
            for (String pattern : HOSTILE_PATTERNS) {
                rule.screen(described(longText(pattern)));
            }
        }
        double slowest = 0;
        for (String pattern : HOSTILE_PATTERNS) {
            ArticleSubmitted article = described(longText(pattern));
            long start = System.nanoTime();
            rule.screen(article);
            slowest = Math.max(slowest, (System.nanoTime() - start) / 1e6);
        }
        System.out.printf("Texte piégé le plus lent : %.1f ms (%d motifs)%n", slowest, HOSTILE_PATTERNS.length);

        // A arrêté le service avant correction : docs/remediation/evidence/hostile-description.md.
        rule.screen(described(("x@" + longText("a.")).substring(0, MAX_DESCRIPTION)));
        System.out.printf("Domaine de milliers de points : pas de débordement de pile%n%n");

        for (String details : CONTACT_DETAILS) {
            System.out.printf("%-32s %s%n", details.replace('\n', '⏎'),
                    rule.screen(described("Contact " + details + " merci")));
        }
    }

    private static ArticleSubmitted described(String description) {
        return new ArticleSubmitted(UUID.randomUUID(), 1, "Figurine", description, "FIGURINE", BigDecimal.TEN);
    }

    private static String longText(String pattern) {
        return pattern.repeat(MAX_DESCRIPTION / pattern.length() + 1).substring(0, MAX_DESCRIPTION);
    }
}
