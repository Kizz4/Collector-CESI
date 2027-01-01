package shop.collector.moderation.screening;

/** Les codes du contrat. Une raison refuse l'article, ou le laisse seulement à vérifier. */
public enum ReasonCode {
    EMAIL_FOUND(true),
    PHONE_FOUND(true),
    DESCRIPTION_TOO_SHORT(true),
    PRICE_ABOVE_CEILING(false),
    CATEGORY_WITHOUT_CEILING(false);

    private final boolean rejects;

    ReasonCode(boolean rejects) {
        this.rejects = rejects;
    }

    public boolean rejects() {
        return rejects;
    }
}
