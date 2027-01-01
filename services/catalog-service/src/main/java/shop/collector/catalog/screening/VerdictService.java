package shop.collector.catalog.screening;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionOperations;
import shop.collector.catalog.article.Article;
import shop.collector.catalog.article.ArticleMetrics;
import shop.collector.catalog.article.ArticleRepository;

/** Applique le verdict du contrôle à l'article (US2). */
@Service
class VerdictService {

    private static final Logger log = LoggerFactory.getLogger(VerdictService.class);

    private final ArticleRepository articles;
    private final ArticleMetrics metrics;
    private final TransactionOperations transaction;
    private final Clock clock = Clock.systemUTC();

    VerdictService(ArticleRepository articles, ArticleMetrics metrics, TransactionOperations transaction) {
        this.articles = articles;
        this.metrics = metrics;
        this.transaction = transaction;
    }

    void apply(ArticleScreened.Payload screened) {
        Instant now = clock.instant();
        Article applied = transaction.execute(status -> articles.findById(screened.articleId())
                .filter(article -> article.applyVerdict(screened.revision(), screened.verdict(), screened.reasons(), now))
                .orElse(null));
        if (applied == null) {
            log.info("Verdict ignoré : article {} absent, déjà traité ou corrigé depuis", screened.articleId());
            return;
        }
        metrics.decided(applied.status(), ArticleMetrics.BY_SCREENING);
        metrics.screened(Duration.between(applied.submittedAt(), now));
        log.info("Article {} : {}", applied.id(), applied.status());
    }
}
