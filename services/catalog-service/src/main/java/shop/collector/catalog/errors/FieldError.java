package shop.collector.catalog.errors;

/** Une erreur de saisie : le champ et un code, jamais une phrase. */
public record FieldError(String field, String code) {
}
