package shop.collector.catalog.article;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import shop.collector.catalog.errors.ApiException;

/** Un article et les règles qui le font changer d'état (backlog, section 2). */
@Entity
@Table(name = "article")
public class Article {

    @Id
    private UUID id;
    private String sellerId;
    private String sellerName;
    private String title;
    private String description;
    private String categoryCode;
    private BigDecimal price;
    private BigDecimal shippingCost;
    @Enumerated(EnumType.STRING)
    private ArticleStatus status;
    private int revision;
    private String reviewComment;
    private String reviewedBy;
    private Instant reviewedAt;
    private Instant submittedAt;
    private Instant publishedAt;
    /** Verrou optimiste : deux changements simultanés, le second échoue. */
    @Version
    private Long version;

    @ElementCollection
    @CollectionTable(name = "article_reason", joinColumns = @JoinColumn(name = "article_id"))
    @OrderColumn(name = "position")
    @Column(name = "code")
    @Enumerated(EnumType.STRING)
    private List<ReasonCode> reasons = new ArrayList<>();

    protected Article() {
    }

    public static Article submit(String sellerId, String sellerName, ArticleDetails details, Instant now) {
        Article article = new Article();
        article.id = UUID.randomUUID();
        article.sellerId = sellerId;
        article.sellerName = sellerName;
        article.describe(details);
        article.status = ArticleStatus.PENDING_SCREENING;
        article.revision = 1;
        article.submittedAt = now;
        return article;
    }

    /**
     * N'agit que sur un article en contrôle et sur le dépôt en cours : un message rejoué ou en retard ne change rien.
     * Rend vrai quand le verdict a été appliqué.
     */
    public boolean applyVerdict(int screenedRevision, Verdict verdict, List<ReasonCode> found, Instant now) {
        if (status != ArticleStatus.PENDING_SCREENING || revision != screenedRevision) {
            return false;
        }
        reasons.clear();
        reasons.addAll(found);
        switch (verdict) {
            case APPROVED -> publish(now);
            case REJECTED -> status = ArticleStatus.REJECTED;
            case NEEDS_REVIEW -> status = ArticleStatus.NEEDS_REVIEW;
        }
        return true;
    }

    public void decide(AdminOutcome outcome, String comment, String adminId, Instant now) {
        if (status != ArticleStatus.NEEDS_REVIEW) {
            throw ApiException.articleNotInReview();
        }
        if (outcome == AdminOutcome.APPROVE) {
            publish(now);
        } else {
            reject(comment);
        }
        reviewedBy = adminId;
        reviewedAt = now;
    }

    /** US3.4 : l'admin retire un article de la vente ; son vendeur peut ensuite le corriger. */
    public void withdraw(String comment, String adminId, Instant now) {
        if (status != ArticleStatus.ONLINE) {
            throw ApiException.articleNotOnline();
        }
        reject(comment);
        // Un doute que l'admin avait levé ne doit pas passer pour la raison du retrait.
        reasons.clear();
        publishedAt = null;
        reviewedBy = adminId;
        reviewedAt = now;
    }

    /** US4.2 : seul son vendeur corrige un article refusé, qui repart en contrôle. */
    public void correct(String correctingSellerId, ArticleDetails details, Instant now) {
        requireSeller(correctingSellerId);
        if (status != ArticleStatus.REJECTED) {
            throw ApiException.articleNotRejected();
        }
        describe(details);
        status = ArticleStatus.PENDING_SCREENING;
        revision++;
        reasons.clear();
        reviewComment = null;
        reviewedBy = null;
        reviewedAt = null;
        submittedAt = now;
    }

    public void requireSeller(String userId) {
        if (!isSoldBy(userId)) {
            throw ApiException.notArticleOwner();
        }
    }

    public boolean isSoldBy(String userId) {
        return sellerId.equals(userId);
    }

    private void publish(Instant now) {
        status = ArticleStatus.ONLINE;
        publishedAt = now;
    }

    private void reject(String comment) {
        if (comment == null || comment.isBlank()) {
            throw new IllegalArgumentException("Un refus demande un motif");
        }
        status = ArticleStatus.REJECTED;
        reviewComment = comment;
    }

    private void describe(ArticleDetails details) {
        title = details.title();
        description = details.description();
        categoryCode = details.categoryCode();
        price = details.price();
        shippingCost = details.shippingCost();
    }

    public UUID id() {
        return id;
    }

    public String sellerName() {
        return sellerName;
    }

    public String title() {
        return title;
    }

    public String description() {
        return description;
    }

    public String categoryCode() {
        return categoryCode;
    }

    public BigDecimal price() {
        return price;
    }

    public BigDecimal shippingCost() {
        return shippingCost;
    }

    public ArticleStatus status() {
        return status;
    }

    public int revision() {
        return revision;
    }

    public List<ReasonCode> reasons() {
        return List.copyOf(reasons);
    }

    public String reviewComment() {
        return reviewComment;
    }

    public String reviewedBy() {
        return reviewedBy;
    }

    public Instant reviewedAt() {
        return reviewedAt;
    }

    public Instant submittedAt() {
        return submittedAt;
    }

    public Instant publishedAt() {
        return publishedAt;
    }
}
