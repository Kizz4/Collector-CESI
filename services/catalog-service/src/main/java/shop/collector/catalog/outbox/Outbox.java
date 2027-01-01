package shop.collector.catalog.outbox;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import shop.collector.catalog.article.Article;
import shop.collector.catalog.observability.CorrelationId;
import tools.jackson.databind.json.JsonMapper;

/** Note l'événement à envoyer dans la base : un dépôt n'est pas perdu quand RabbitMQ est arrêté. */
@Component
public class Outbox {

    private final JdbcClient jdbc;
    private final JsonMapper json;
    private final Clock clock = Clock.systemUTC();

    Outbox(JdbcClient jdbc, JsonMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    /** MANDATORY : refuse d'être appelé hors de la transaction qui écrit l'article. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void articleSubmitted(Article article) {
        Instant now = clock.instant();
        ArticleSubmitted event = new ArticleSubmitted(
                UUID.randomUUID(),
                ArticleSubmitted.TYPE,
                1,
                CorrelationId.current(),
                now,
                new ArticleSubmitted.Payload(article.id(), article.revision(), article.title(), article.description(),
                        article.categoryCode(), article.price()));
        jdbc.sql("""
                        insert into outbox_event (id, routing_key, event_type, correlation_id, payload, created_at)
                        values (?, ?, ?, ?, ?, ?)""")
                .params(event.eventId(), ArticleSubmitted.ROUTING_KEY, event.eventType(), event.correlationId(),
                        json.writeValueAsString(event), Timestamp.from(now))
                .update();
    }
}
