package shop.collector.catalog.photo;

import java.time.Duration;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;
import shop.collector.catalog.article.Article;
import shop.collector.catalog.article.ArticleRepository;
import shop.collector.catalog.article.ArticleStatus;
import shop.collector.catalog.errors.ApiException;

@RestController
public class PhotoController {

    private final ArticleRepository articles;
    private final PhotoRepository photos;

    PhotoController(ArticleRepository articles, PhotoRepository photos) {
        this.articles = articles;
        this.photos = photos;
    }

    /** Ouverte à tous si l'article est en ligne ; sinon à son vendeur et à l'admin, « introuvable » pour les autres. */
    @GetMapping("/api/articles/{articleId}/photos/{photoId}")
    @Transactional(readOnly = true)
    public ResponseEntity<byte[]> photo(
            @PathVariable UUID articleId, @PathVariable UUID photoId, Authentication caller) {
        Article article = articles.findById(articleId).orElseThrow(ApiException::articleNotFound);
        boolean online = article.status() == ArticleStatus.ONLINE;
        if (!online && !maySeeOffline(article, caller)) {
            throw ApiException.articleNotFound();
        }
        Photo photo = photos.findByIdAndArticleId(photoId, articleId).orElseThrow(ApiException::articleNotFound);
        CacheControl cache = online
                ? CacheControl.maxAge(Duration.ofDays(1)).cachePublic().immutable()
                : CacheControl.noStore().cachePrivate();
        // X-Content-Type-Options: nosniff est ajouté par Spring Security à toute réponse.
        return ResponseEntity.ok().cacheControl(cache).contentType(MediaType.IMAGE_JPEG).body(photo.content());
    }

    private static boolean maySeeOffline(Article article, Authentication caller) {
        return caller != null
                && (article.isSoldBy(caller.getName())
                        || caller.getAuthorities().contains(new SimpleGrantedAuthority("ROLE_ADMIN")));
    }
}
