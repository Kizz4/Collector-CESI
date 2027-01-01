package shop.collector.catalog.errors;

import java.util.List;

/** Toutes les erreurs de saisie d'une requête, ensemble (US1.2). */
public class ValidationException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final transient List<FieldError> errors;

    public ValidationException(List<FieldError> errors) {
        super("Saisie refusée");
        this.errors = List.copyOf(errors);
    }

    public ValidationException(String field, String code) {
        this(List.of(new FieldError(field, code)));
    }

    public List<FieldError> errors() {
        return List.copyOf(errors);
    }
}
