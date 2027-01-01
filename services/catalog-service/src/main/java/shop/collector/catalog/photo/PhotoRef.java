package shop.collector.catalog.photo;

import java.util.UUID;

/** Une photo sans son contenu. */
public record PhotoRef(UUID articleId, UUID id) {

    String url() {
        return "/api/articles/" + articleId + "/photos/" + id;
    }
}
