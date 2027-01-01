package shop.collector.catalog.article;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Le suivi d'un article, pour son vendeur (SellerArticle) et pour l'admin (ReviewArticle, avec sellerName).
 * Un champ vide est absent de la réponse.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record SellerArticle(
        UUID id,
        String title,
        String description,
        Category category,
        BigDecimal price,
        BigDecimal shippingCost,
        List<String> photoUrls,
        ArticleStatus status,
        int revision,
        List<ReasonCode> reasons,
        String reviewComment,
        Instant submittedAt,
        Instant publishedAt,
        String sellerName) {

    public SellerArticle {
        photoUrls = List.copyOf(photoUrls);
        reasons = List.copyOf(reasons);
    }
}
