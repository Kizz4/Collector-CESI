package shop.collector.moderation.events;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** L'enveloppe commune des messages reçus ; le contenu reste en JSON dans payload. */
public record MessageEnvelope(
        UUID eventId, String eventType, int eventVersion, String correlationId, Instant occurredAt, JsonNode payload) {

    private static final String SUBMITTED_TYPE = "ArticleSubmitted";
    private static final int KNOWN_VERSION = 1;
    private static final int CORRELATION_ID_MAX_LENGTH = 64;
    private static final UUID EMPTY_ID = new UUID(0, 0);

    /** Un champ absent ou null arrête la lecture ; un champ ajouté au contrat est ignoré. */
    private static final JsonMapper JSON = JsonMapper.builder()
            .enable(
                    DeserializationFeature.FAIL_ON_MISSING_CREATOR_PROPERTIES,
                    DeserializationFeature.FAIL_ON_NULL_CREATOR_PROPERTIES)
            .build();

    /** Refuse un JSON illisible, une enveloppe incomplète, un type ou une version inconnus. */
    public static MessageEnvelope read(byte[] body) {
        MessageEnvelope envelope = parse(body)
                .filter(MessageEnvelope::isComplete)
                .orElseThrow(() -> new MessageRejectedException("Enveloppe illisible ou incomplète"));
        if (!SUBMITTED_TYPE.equals(envelope.eventType)) {
            throw new MessageRejectedException("Type de message inconnu");
        }
        if (envelope.eventVersion != KNOWN_VERSION) {
            throw new MessageRejectedException("Version de message inconnue : " + envelope.eventVersion);
        }
        return envelope;
    }

    public ArticleSubmitted articleSubmitted() {
        ArticleSubmitted article;
        try {
            article = JSON.treeToValue(payload, ArticleSubmitted.class);
        } catch (JacksonException e) {
            throw new MessageRejectedException("Contenu illisible ou incomplet");
        }
        if (article.articleId().equals(EMPTY_ID) || article.revision() < 1 || article.price().signum() < 0) {
            throw new MessageRejectedException("Contenu hors contrat");
        }
        return article;
    }

    /** L'erreur de Jackson n'est pas gardée : elle recopie des morceaux du message, donc du texte du vendeur. */
    private static Optional<MessageEnvelope> parse(byte[] body) {
        try {
            return Optional.ofNullable(JSON.readValue(body, MessageEnvelope.class));
        } catch (JacksonException e) {
            return Optional.empty();
        }
    }

    /** Pour un UUID, Jackson transforme une chaîne vide en zéros au lieu d'échouer. */
    private boolean isComplete() {
        return !eventId.equals(EMPTY_ID)
                && !correlationId.isEmpty()
                && correlationId.length() <= CORRELATION_ID_MAX_LENGTH
                && payload.isObject();
    }
}
