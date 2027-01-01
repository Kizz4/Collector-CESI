package shop.collector.catalog.submission;

import java.time.Clock;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionOperations;
import shop.collector.catalog.article.Article;
import shop.collector.catalog.article.ArticleMetrics;
import shop.collector.catalog.article.ArticleRepository;
import shop.collector.catalog.article.SellerArticle;
import shop.collector.catalog.article.SellerArticles;
import shop.collector.catalog.errors.ApiException;
import shop.collector.catalog.outbox.Outbox;
import shop.collector.catalog.photo.Photo;
import shop.collector.catalog.photo.PhotoRepository;

/** Dépose et corrige : l'article, ses photos et l'événement à envoyer sont écrits dans la même transaction. */
@Service
class SubmissionService {

    private final ArticleRepository articles;
    private final PhotoRepository photos;
    private final Outbox outbox;
    private final SellerArticles views;
    private final ArticleMetrics metrics;
    private final TransactionOperations transaction;
    private final Clock clock = Clock.systemUTC();

    SubmissionService(ArticleRepository articles, PhotoRepository photos, Outbox outbox, SellerArticles views,
            ArticleMetrics metrics, TransactionOperations transaction) {
        this.articles = articles;
        this.photos = photos;
        this.outbox = outbox;
        this.views = views;
        this.metrics = metrics;
        this.transaction = transaction;
    }

    SellerArticle submit(String sellerId, String sellerName, ArticleForm.Submission form) {
        SellerArticle result = transaction.execute(status -> {
            Article article = articles.saveAndFlush(
                    Article.submit(sellerId, sellerName, form.details(), clock.instant()));
            return sendToScreening(article, form.photos());
        });
        metrics.submitted();
        return result;
    }

    /** Refuse avant de traiter les photos quand l'article n'est pas au vendeur. */
    void requireOwned(UUID articleId, String sellerId) {
        articles.findById(articleId).orElseThrow(ApiException::articleNotFound).requireSeller(sellerId);
    }

    SellerArticle correct(UUID articleId, String sellerId, ArticleForm.Submission form) {
        SellerArticle result = transaction.execute(status -> {
            Article article = articles.findById(articleId).orElseThrow(ApiException::articleNotFound);
            article.correct(sellerId, form.details(), clock.instant());
            // Avant les photos : de deux corrections simultanées, la seconde échoue ici (verrou optimiste).
            articles.flush();
            photos.deleteByArticle(articleId);
            return sendToScreening(article, form.photos());
        });
        metrics.submitted();
        return result;
    }

    private SellerArticle sendToScreening(Article article, List<byte[]> jpegs) {
        for (int position = 0; position < jpegs.size(); position++) {
            photos.save(new Photo(article.id(), position, jpegs.get(position)));
        }
        outbox.articleSubmitted(article);
        return views.forSeller(article);
    }
}
