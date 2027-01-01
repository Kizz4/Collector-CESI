package shop.collector.catalog.screening;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import shop.collector.catalog.article.ReasonCode;
import shop.collector.catalog.article.Verdict;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

/** L'événement ArticleScreened et son enveloppe (contracts/events/article-screened.v1.schema.json). */
record ArticleScreened(
        UUID eventId, String eventType, int eventVersion, String correlationId, Instant occurredAt, Payload payload) {

    static final String TYPE = "ArticleScreened";

    /** Un champ absent ou null arrête la lecture ; un champ inconnu est ignoré. */
    private static final JsonMapper JSON = JsonMapper.builder()
            .enable(
                    DeserializationFeature.FAIL_ON_MISSING_CREATOR_PROPERTIES,
                    DeserializationFeature.FAIL_ON_NULL_CREATOR_PROPERTIES)
            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .build();

    record Payload(UUID articleId, int revision, Verdict verdict, List<ReasonCode> reasons) {
        Payload {
            reasons = List.copyOf(reasons);
        }

        boolean isConsistent() {
            return revision >= 1 && (verdict == Verdict.APPROVED) == reasons.isEmpty();
        }
    }

    /** Refuse un message illisible, d'un autre type, d'une autre version ou incohérent : il ira dans la DLQ. */
    static ArticleScreened read(byte[] body) {
        ArticleScreened event;
        try {
            event = JSON.readValue(body, ArticleScreened.class);
        } catch (JacksonException e) {
            // Sans la cause : elle recopie des morceaux du message.
            throw new MessageRejectedException("Message illisible ou incomplet");
        }
        if (event == null || !TYPE.equals(event.eventType) || event.eventVersion != 1) {
            throw new MessageRejectedException("Type ou version inconnus");
        }
        if (event.correlationId.isBlank() || !event.payload.isConsistent()) {
            throw new MessageRejectedException("Contenu incohérent");
        }
        return event;
    }
}
