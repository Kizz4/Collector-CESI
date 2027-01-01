package shop.collector.catalog.article;

import java.math.BigDecimal;

/** Ce que le vendeur saisit, déjà validé. */
public record ArticleDetails(
        String title, String description, String categoryCode, BigDecimal price, BigDecimal shippingCost) {
}
