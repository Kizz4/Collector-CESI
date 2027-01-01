package shop.collector.catalog.seller;

import java.util.List;
import java.util.UUID;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;
import shop.collector.catalog.article.Article;
import shop.collector.catalog.article.ArticleRepository;
import shop.collector.catalog.article.SellerArticle;
import shop.collector.catalog.article.SellerArticles;
import shop.collector.catalog.errors.ApiException;

/** US4.1 et US4.3 : un vendeur suit ses articles, et seulement les siens. */
@RestController
@Transactional(readOnly = true)
public class MyArticlesController {

    private final ArticleRepository articles;
    private final SellerArticles views;

    MyArticlesController(ArticleRepository articles, SellerArticles views) {
        this.articles = articles;
        this.views = views;
    }

    @GetMapping("/api/me/articles")
    public List<SellerArticle> mine(Authentication seller) {
        return views.forSeller(articles.findBySellerIdOrderBySubmittedAtDesc(seller.getName()));
    }

    @GetMapping("/api/me/articles/{articleId}")
    public SellerArticle one(@PathVariable UUID articleId, Authentication seller) {
        Article article = articles.findById(articleId).orElseThrow(ApiException::articleNotFound);
        article.requireSeller(seller.getName());
        return views.forSeller(article);
    }
}
