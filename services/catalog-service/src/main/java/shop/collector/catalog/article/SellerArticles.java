package shop.collector.catalog.article;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Component;
import shop.collector.catalog.photo.PhotoRepository;

/** Met des articles sous la forme rendue au vendeur et à l'admin. À appeler dans une transaction. */
@Component
public class SellerArticles {

    private final CategoryRepository categories;
    private final PhotoRepository photos;

    SellerArticles(CategoryRepository categories, PhotoRepository photos) {
        this.categories = categories;
        this.photos = photos;
    }

    public SellerArticle forSeller(Article article) {
        return describe(List.of(article), false).getFirst();
    }

    public List<SellerArticle> forSeller(List<Article> articles) {
        return describe(articles, false);
    }

    public SellerArticle forAdmin(Article article) {
        return describe(List.of(article), true).getFirst();
    }

    public List<SellerArticle> forAdmin(List<Article> articles) {
        return describe(articles, true);
    }

    private List<SellerArticle> describe(List<Article> articles, boolean withSellerName) {
        Map<String, Category> byCode = categories.byCode();
        Map<UUID, List<String>> urls = photos.urlsByArticle(articles.stream().map(Article::id).toList());
        return articles.stream()
                .map(article -> new SellerArticle(
                        article.id(),
                        article.title(),
                        article.description(),
                        byCode.get(article.categoryCode()),
                        article.price(),
                        article.shippingCost(),
                        urls.getOrDefault(article.id(), List.of()),
                        article.status(),
                        article.revision(),
                        article.reasons(),
                        article.reviewComment(),
                        article.submittedAt(),
                        article.publishedAt(),
                        withSellerName ? article.sellerName() : null))
                .toList();
    }
}
