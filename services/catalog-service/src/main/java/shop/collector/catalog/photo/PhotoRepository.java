package shop.collector.catalog.photo;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface PhotoRepository extends JpaRepository<Photo, UUID> {

    @Query("""
            select new shop.collector.catalog.photo.PhotoRef(p.articleId, p.id)
            from Photo p where p.articleId in :articleIds order by p.articleId, p.position""")
    List<PhotoRef> findRefs(Collection<UUID> articleIds);

    Optional<Photo> findByIdAndArticleId(UUID id, UUID articleId);

    @Modifying
    @Query("delete from Photo p where p.articleId = :articleId")
    void deleteByArticle(UUID articleId);

    /** Les adresses des photos de chaque article, dans l'ordre du dépôt : la première est la couverture. */
    default Map<UUID, List<String>> urlsByArticle(Collection<UUID> articleIds) {
        return findRefs(articleIds).stream()
                .collect(Collectors.groupingBy(PhotoRef::articleId, Collectors.mapping(PhotoRef::url, Collectors.toList())));
    }
}
