package shop.collector.catalog.photo;

/** Une photo refusée ; le code est celui de l'erreur de saisie. */
public class PhotoRefusedException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final String code;

    PhotoRefusedException(String code) {
        super(code);
        this.code = code;
    }

    public String code() {
        return code;
    }
}
