package shop.collector.catalog.article;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import java.time.Duration;
import java.util.List;
import org.springframework.stereotype.Component;

/** Les mesures métier du plan, section 3. À appeler après la transaction : un changement annulé ne compte pas. */
@Component
public class ArticleMetrics {

    public static final String BY_SCREENING = "screening";
    public static final String BY_ADMIN = "admin";

    private final MeterRegistry registry;
    private final Counter submitted;
    private final Timer screeningDelay;

    ArticleMetrics(MeterRegistry registry) {
        this.registry = registry;
        this.submitted = Counter.builder("collector.articles.submitted").register(registry);
        this.screeningDelay = Timer.builder("collector.screening.delay")
                .serviceLevelObjectives(
                        Duration.ofMillis(250), Duration.ofMillis(500), Duration.ofSeconds(1), Duration.ofSeconds(2),
                        Duration.ofSeconds(5), Duration.ofSeconds(15), Duration.ofSeconds(60), Duration.ofMinutes(5))
                .register(registry);
        // Créés à zéro dès le démarrage, pour que Prometheus voie la première décision.
        for (ArticleStatus status : List.of(ArticleStatus.ONLINE, ArticleStatus.REJECTED, ArticleStatus.NEEDS_REVIEW)) {
            decisions(status, BY_SCREENING);
        }
        decisions(ArticleStatus.ONLINE, BY_ADMIN);
        decisions(ArticleStatus.REJECTED, BY_ADMIN);
    }

    public void submitted() {
        submitted.increment();
    }

    public void decided(ArticleStatus status, String by) {
        decisions(status, by).increment();
    }

    public void screened(Duration sinceSubmission) {
        screeningDelay.record(sinceSubmission);
    }

    private Counter decisions(ArticleStatus status, String by) {
        return Counter.builder("collector.articles.decided")
                .tag("status", status.name())
                .tag("by", by)
                .register(registry);
    }
}
