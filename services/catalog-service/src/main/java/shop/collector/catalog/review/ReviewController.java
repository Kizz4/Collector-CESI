package shop.collector.catalog.review;

import java.time.Clock;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.support.TransactionOperations;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import shop.collector.catalog.article.AdminOutcome;
import shop.collector.catalog.article.Article;
import shop.collector.catalog.article.ArticleMetrics;
import shop.collector.catalog.article.ArticleRepository;
import shop.collector.catalog.article.ArticleStatus;
import shop.collector.catalog.article.SellerArticle;
import shop.collector.catalog.article.SellerArticles;
import shop.collector.catalog.errors.ApiException;
import shop.collector.catalog.errors.ValidationException;

/** US3 : l'admin tranche les cas douteux et retire de la vente un article en ligne. */
@RestController
public class ReviewController {

    private static final int MIN_COMMENT = 5;
    private static final int MAX_COMMENT = 500;

    private final ArticleRepository articles;
    private final SellerArticles views;
    private final ArticleMetrics metrics;
    private final TransactionOperations transaction;
    private final Clock clock = Clock.systemUTC();

    ReviewController(ArticleRepository articles, SellerArticles views, ArticleMetrics metrics,
            TransactionOperations transaction) {
        this.articles = articles;
        this.views = views;
        this.metrics = metrics;
        this.transaction = transaction;
    }

    public record Decision(AdminOutcome outcome, String comment) {
    }

    public record Withdrawal(String comment) {
    }

    @GetMapping("/api/admin/articles/needs-review")
    public List<SellerArticle> needsReview() {
        return transaction.execute(status ->
                views.forAdmin(articles.findByStatusOrderBySubmittedAtAsc(ArticleStatus.NEEDS_REVIEW)));
    }

    @PostMapping("/api/admin/articles/{articleId}/decision")
    public SellerArticle decide(
            @PathVariable UUID articleId, @RequestBody Decision decision, Authentication admin) {
        check(decision);
        return apply(articleId, article ->
                article.decide(decision.outcome(), decision.comment(), admin.getName(), clock.instant()));
    }

    /** US3.4. À part de la décision : un refus parti d'une liste périmée ne doit pas retirer un article accepté. */
    @PostMapping("/api/admin/articles/{articleId}/withdrawal")
    public SellerArticle withdraw(
            @PathVariable UUID articleId, @RequestBody Withdrawal withdrawal, Authentication admin) {
        checkComment(withdrawal.comment());
        return apply(articleId, article ->
                article.withdraw(withdrawal.comment(), admin.getName(), clock.instant()));
    }

    private SellerArticle apply(UUID articleId, Consumer<Article> change) {
        SellerArticle result = transaction.execute(status -> {
            Article article = articles.findById(articleId).orElseThrow(ApiException::articleNotFound);
            change.accept(article);
            articles.flush();
            return views.forAdmin(article);
        });
        metrics.decided(result.status(), ArticleMetrics.BY_ADMIN);
        return result;
    }

    private static void check(Decision decision) {
        if (decision.outcome() == null) {
            throw new ValidationException("outcome", "REQUIRED");
        }
        String comment = decision.comment();
        // Accepter ne demande pas de motif, mais un motif envoyé suit les mêmes règles.
        if (decision.outcome() == AdminOutcome.REJECT || comment != null && !comment.isBlank()) {
            checkComment(comment);
        }
    }

    private static void checkComment(String comment) {
        if (comment == null || comment.isBlank()) {
            throw new ValidationException("comment", "REQUIRED");
        } else if (comment.length() < MIN_COMMENT) {
            throw new ValidationException("comment", "TOO_SHORT");
        } else if (comment.length() > MAX_COMMENT) {
            throw new ValidationException("comment", "TOO_LONG");
        } else if (comment.indexOf('\0') >= 0) {
            throw new ValidationException("comment", "INVALID");
        }
    }
}
