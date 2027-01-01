package shop.collector.moderation.screening;

import java.math.BigDecimal;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Component;
import shop.collector.moderation.ModerationProperties;
import shop.collector.moderation.events.ArticleSubmitted;

@Component
public class PriceCeilingRule implements ScreeningRule {

    private final Map<String, BigDecimal> ceilings;

    PriceCeilingRule(ModerationProperties properties) {
        this.ceilings = properties.priceCeilings();
    }

    @Override
    public Set<ReasonCode> screen(ArticleSubmitted article) {
        BigDecimal ceiling = ceilings.get(article.categoryCode());
        if (ceiling == null) {
            return Set.of(ReasonCode.CATEGORY_WITHOUT_CEILING);
        }
        return article.price().compareTo(ceiling) > 0 ? Set.of(ReasonCode.PRICE_ABOVE_CEILING) : Set.of();
    }
}
