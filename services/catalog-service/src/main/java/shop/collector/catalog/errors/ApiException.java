package shop.collector.catalog.errors;

import org.springframework.http.HttpStatus;

/** Un refus prévu, rendu en problem+json avec un code stable que le site traduit. */
public class ApiException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final HttpStatus status;
    private final String code;

    public ApiException(HttpStatus status, String code, String title) {
        super(title);
        this.status = status;
        this.code = code;
    }

    public static ApiException articleNotFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "ARTICLE_NOT_FOUND", "Article introuvable");
    }

    public static ApiException notArticleOwner() {
        return new ApiException(HttpStatus.FORBIDDEN, "NOT_ARTICLE_OWNER", "Cet article est à un autre vendeur");
    }

    public static ApiException articleNotRejected() {
        return new ApiException(HttpStatus.CONFLICT, "ARTICLE_NOT_REJECTED", "Cet article n'est pas refusé");
    }

    public static ApiException articleNotInReview() {
        return new ApiException(HttpStatus.CONFLICT, "ARTICLE_NOT_IN_REVIEW", "Cet article n'est plus à vérifier");
    }

    public static ApiException articleNotOnline() {
        return new ApiException(HttpStatus.CONFLICT, "ARTICLE_NOT_ONLINE", "Cet article n'est pas en ligne");
    }

    public HttpStatus status() {
        return status;
    }

    public String code() {
        return code;
    }
}
