package shop.collector.catalog.observability;

import java.util.UUID;
import org.slf4j.MDC;

/** L'identifiant qui suit une demande dans les journaux et les événements ; rangé dans le MDC du fil courant. */
public final class CorrelationId {

    public static final String HEADER = "X-Correlation-Id";
    public static final String LOG_FIELD = "correlationId";

    /** Limite du schéma des événements. */
    private static final int MAX_LENGTH = 64;

    private CorrelationId() {
    }

    /** Garde l'identifiant reçu s'il est utilisable, sinon en crée un. */
    public static String acceptOrCreate(String received) {
        boolean usable = received != null
                && !received.isBlank()
                && received.length() <= MAX_LENGTH
                && received.chars().noneMatch(Character::isISOControl);
        return usable ? received : UUID.randomUUID().toString();
    }

    public static String current() {
        return acceptOrCreate(MDC.get(LOG_FIELD));
    }
}
