package shop.collector.catalog.errors;

import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;

/** Forme commune des erreurs (RFC 9457 avec un code), pour les contrôleurs et pour la sécurité. */
public final class Problems {

    private Problems() {
    }

    public static ProblemDetail of(HttpStatusCode status, String code, String title) {
        ProblemDetail problem = ProblemDetail.forStatus(status);
        problem.setTitle(title);
        problem.setProperty("code", code);
        return problem;
    }
}
