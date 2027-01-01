package shop.collector.catalog.catalogue;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import shop.collector.catalog.article.Article;
import shop.collector.catalog.article.ArticleRepository;
import shop.collector.catalog.article.ArticleStatus;
import shop.collector.catalog.article.Category;
import shop.collector.catalog.article.CategoryRepository;
import shop.collector.catalog.errors.ApiException;
import shop.collector.catalog.errors.FieldError;
import shop.collector.catalog.errors.ValidationException;
import shop.collector.catalog.photo.PhotoRepository;

/** Le catalogue public (US5) : seulement les articles en ligne, sans compte. */
@RestController
@Transactional(readOnly = true)
public class CatalogueController {

    private static final int MAX_PAGE_SIZE = 50;
    private static final int MAX_CATEGORY_LENGTH = 32;

    private final ArticleRepository articles;
    private final CategoryRepository categories;
    private final PhotoRepository photos;

    CatalogueController(ArticleRepository articles, CategoryRepository categories, PhotoRepository photos) {
        this.articles = articles;
        this.categories = categories;
        this.photos = photos;
    }

    @GetMapping("/api/categories")
    public List<Category> categories() {
        return categories.findAllByOrderByLabelAsc();
    }

    @GetMapping("/api/articles")
    public ArticlePage online(
            @RequestParam(required = false) String category,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "12") int size) {
        check(category, page, size);
        PageRequest request = PageRequest.of(page, size, Sort.by(Sort.Order.desc("publishedAt"), Sort.Order.asc("id")));
        Page<Article> found = category == null || category.isEmpty()
                ? articles.findByStatus(ArticleStatus.ONLINE, request)
                : articles.findByStatusAndCategoryCode(ArticleStatus.ONLINE, category, request);
        Map<String, Category> byCode = categories.byCode();
        Map<UUID, List<String>> urls = photos.urlsByArticle(found.map(Article::id).getContent());
        List<ArticleSummary> items = found.stream()
                .map(article -> new ArticleSummary(
                        article.id(),
                        article.title(),
                        byCode.get(article.categoryCode()),
                        article.price(),
                        article.shippingCost(),
                        urls.get(article.id()).getFirst(),
                        article.publishedAt()))
                .toList();
        return new ArticlePage(items, page, size, found.getTotalElements(), found.getTotalPages());
    }

    /** US5.3 : inconnu ou pas en ligne donnent la même réponse. */
    @GetMapping("/api/articles/{articleId}")
    public PublicArticle article(@PathVariable UUID articleId) {
        Article article = articles.findById(articleId)
                .filter(found -> found.status() == ArticleStatus.ONLINE)
                .orElseThrow(ApiException::articleNotFound);
        return new PublicArticle(
                article.id(),
                article.title(),
                article.description(),
                categories.byCode().get(article.categoryCode()),
                article.price(),
                article.shippingCost(),
                photos.urlsByArticle(List.of(articleId)).getOrDefault(articleId, List.of()),
                article.sellerName(),
                article.publishedAt());
    }

    private static void check(String category, int page, int size) {
        List<FieldError> errors = new ArrayList<>();
        if (category != null && category.length() > MAX_CATEGORY_LENGTH) {
            errors.add(new FieldError("category", "TOO_LONG"));
        }
        if (page < 0) {
            errors.add(new FieldError("page", "OUT_OF_RANGE"));
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            errors.add(new FieldError("size", "OUT_OF_RANGE"));
        }
        if (!errors.isEmpty()) {
            throw new ValidationException(errors);
        }
    }

    public record ArticleSummary(
            UUID id, String title, Category category, BigDecimal price, BigDecimal shippingCost, String coverPhotoUrl,
            Instant publishedAt) {
    }

    public record ArticlePage(List<ArticleSummary> items, int page, int size, long totalItems, int totalPages) {
        public ArticlePage {
            items = List.copyOf(items);
        }
    }

    public record PublicArticle(
            UUID id, String title, String description, Category category, BigDecimal price, BigDecimal shippingCost,
            List<String> photoUrls, String sellerName, Instant publishedAt) {
        public PublicArticle {
            photoUrls = List.copyOf(photoUrls);
        }
    }
}
