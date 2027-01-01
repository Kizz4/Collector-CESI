package shop.collector.moderation.events;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import shop.collector.moderation.screening.ReasonCode;
import shop.collector.moderation.screening.ScreeningResult;
import shop.collector.moderation.screening.Verdict;

/** Message complet ArticleScreened : enveloppe et contenu (contracts/events). */
public record ArticleScreened(
        UUID eventId, String eventType, int eventVersion, String correlationId, Instant occurredAt, Payload payload) {

    public static final String EVENT_TYPE = "ArticleScreened";

    public record Payload(UUID articleId, int revision, Verdict verdict, List<ReasonCode> reasons) {
        public Payload {
            reasons = List.copyOf(reasons);
        }
    }

    public static ArticleScreened of(ArticleSubmitted article, ScreeningResult result, String correlationId) {
        return new ArticleScreened(
                UUID.randomUUID(),
                EVENT_TYPE,
                1,
                correlationId,
                Instant.now(),
                new Payload(article.articleId(), article.revision(), result.verdict(), result.reasons()));
    }
}
