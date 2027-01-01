package shop.collector.moderation.screening;

import java.util.Set;
import shop.collector.moderation.events.ArticleSubmitted;

/** Une règle de contrôle. Toute classe annotée @Component qui l'implémente est appliquée. */
public interface ScreeningRule {

    /** Les raisons trouvées ; vide quand la règle est respectée. */
    Set<ReasonCode> screen(ArticleSubmitted article);
}
