package shop.collector.moderation.events;

import java.math.BigDecimal;
import java.util.UUID;

/** Contenu de l'événement ArticleSubmitted (contracts/events). */
public record ArticleSubmitted(
        UUID articleId, int revision, String title, String description, String categoryCode, BigDecimal price) {}
