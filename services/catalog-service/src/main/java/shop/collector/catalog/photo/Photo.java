package shop.collector.catalog.photo;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;

/** Une photo réencodée. Son contenu n'est lu que pour la servir, jamais pour une liste. */
@Entity
@Table(name = "photo")
public class Photo {

    @Id
    private UUID id;
    // Écrites ici, lues seulement par des requêtes JPQL ou SQL.
    @Column(name = "article_id")
    private UUID articleId;
    @Column(name = "position")
    private int position;
    private byte[] content;
    @Column(name = "size_bytes")
    private int sizeBytes;

    protected Photo() {
    }

    public Photo(UUID articleId, int position, byte[] jpeg) {
        this.id = UUID.randomUUID();
        this.articleId = articleId;
        this.position = position;
        this.content = jpeg.clone();
        this.sizeBytes = jpeg.length;
    }

    public byte[] content() {
        return content.clone();
    }
}
