package shop.collector.moderation.screening;

import java.util.EnumSet;
import java.util.Set;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;
import shop.collector.moderation.events.ArticleSubmitted;

/** Email ou téléphone dans le titre ou la description. Les contournements non vus sont listés dans le README. */
@Component
public class ContactDetailsRule implements ScreeningRule {

    // Les quantificateurs possessifs (++) évitent qu'un long texte fasse exploser le temps de recherche.
    // Dix niveaux de domaine au plus : Java empile chaque répétition d'un groupe, et sans borne un texte
    // « x@a.a.a… » fait déborder la pile.
    private static final Pattern EMAIL = Pattern.compile(
            "(?<![\\p{L}\\p{N}._%+-])[\\p{L}\\p{N}._%+-]++@(?:[\\p{L}\\p{N}-]++\\.){1,10}\\p{L}{2,}");

    /** Au plus trois caractères entre deux groupes : espaces (insécables comprises), points ou tirets. */
    private static final String SEPARATOR = "[\\h.-]{0,3}+";

    /** 06 12 34 56 78, +33 6 12 34 56 78, +33 (0)6…, 0033 6… : un chiffre puis quatre paires. */
    private static final String FRENCH_NUMBER = "(?:(?:\\+|00)" + SEPARATOR + "33" + SEPARATOR
            + "(?:\\(0\\)" + SEPARATOR + ")?+|0)[1-9](?:" + SEPARATOR + "\\d{2}){4}";

    /** « + » puis 8 à 15 chiffres (E.164), parenthèses et séparateurs permis. */
    private static final String INTERNATIONAL_NUMBER = "\\+[1-9](?:[\\h.()-]{0,3}+\\d){7,14}";

    // Collé à une lettre ou à un chiffre, c'est un numéro de série ou une référence, pas un téléphone.
    private static final Pattern PHONE = Pattern.compile(
            "(?<![\\p{L}\\p{N}])(?:" + FRENCH_NUMBER + "|" + INTERNATIONAL_NUMBER + ")(?![\\p{L}\\p{N}])");

    @Override
    public Set<ReasonCode> screen(ArticleSubmitted article) {
        Set<ReasonCode> reasons = EnumSet.noneOf(ReasonCode.class);
        // Titre et description séparés : leurs chiffres ne doivent pas se recoller.
        for (String text : new String[] {article.title(), article.description()}) {
            if (EMAIL.matcher(text).find()) {
                reasons.add(ReasonCode.EMAIL_FOUND);
            }
            if (PHONE.matcher(text).find()) {
                reasons.add(ReasonCode.PHONE_FOUND);
            }
        }
        return reasons;
    }
}
