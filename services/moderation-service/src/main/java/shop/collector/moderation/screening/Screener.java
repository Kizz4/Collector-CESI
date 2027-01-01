package shop.collector.moderation.screening;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Component;
import shop.collector.moderation.events.ArticleSubmitted;

/** Applique toutes les règles et en tire le verdict : un refus l'emporte sur un doute. */
@Component
public class Screener {

    private final List<ScreeningRule> rules;

    Screener(List<ScreeningRule> rules) {
        this.rules = List.copyOf(rules);
    }

    public ScreeningResult screen(ArticleSubmitted article) {
        Set<ReasonCode> reasons = EnumSet.noneOf(ReasonCode.class);
        rules.forEach(rule -> reasons.addAll(rule.screen(article)));
        return new ScreeningResult(verdictFor(reasons), List.copyOf(reasons));
    }

    private static Verdict verdictFor(Set<ReasonCode> reasons) {
        if (reasons.isEmpty()) {
            return Verdict.APPROVED;
        }
        return reasons.stream().anyMatch(ReasonCode::rejects) ? Verdict.REJECTED : Verdict.NEEDS_REVIEW;
    }
}
