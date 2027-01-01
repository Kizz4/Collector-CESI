package shop.collector.catalog.article;

import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ArticleRepository extends JpaRepository<Article, UUID> {

    Page<Article> findByStatus(ArticleStatus status, Pageable page);

    Page<Article> findByStatusAndCategoryCode(ArticleStatus status, String categoryCode, Pageable page);

    List<Article> findBySellerIdOrderBySubmittedAtDesc(String sellerId);

    List<Article> findByStatusOrderBySubmittedAtAsc(ArticleStatus status);
}
