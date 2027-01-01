package shop.collector.moderation.screening;

import java.util.Set;
import org.springframework.stereotype.Component;
import shop.collector.moderation.events.ArticleSubmitted;

@Component
public class DescriptionLengthRule implements ScreeningRule {

    private static final int MINIMUM_LENGTH = 50;

    @Override
    public Set<ReasonCode> screen(ArticleSubmitted article) {
        String description = article.description().strip();
        // En caractères, pas en char Java : un emoji compte pour un.
        int length = description.codePointCount(0, description.length());
        return length < MINIMUM_LENGTH ? Set.of(ReasonCode.DESCRIPTION_TOO_SHORT) : Set.of();
    }
}
