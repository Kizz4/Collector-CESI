package shop.collector.catalog.outbox;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** L'événement ArticleSubmitted et son enveloppe (contracts/events/article-submitted.v1.schema.json). */
record ArticleSubmitted(
        UUID eventId, String eventType, int eventVersion, String correlationId, Instant occurredAt, Payload payload) {

    static final String TYPE = "ArticleSubmitted";
    static final String ROUTING_KEY = "article.submitted";

    record Payload(
            UUID articleId, int revision, String title, String description, String categoryCode, BigDecimal price) {
    }
}
