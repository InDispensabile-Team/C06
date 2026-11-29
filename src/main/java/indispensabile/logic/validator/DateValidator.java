package indispensabile.logic.validator;

import indispensabile.logic.exception.ValidationException;
import java.time.Clock;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;

/**
 * Validatore di date (RF_GDP_04: scadenza >= oggi). Il {@link Clock} e' iniettabile per i test.
 * Stateless. La finestra di 24h (RF_GDP_05) e' su PantryItem, non qui.
 */
public class DateValidator {

    public static final String MSG_EXPIRATION_NULL = "La data di scadenza e' obbligatoria.";
    public static final String MSG_EXPIRATION_PAST = "La data di scadenza non puo' essere nel passato.";
    public static final String MSG_RANGE_NULL = "Data di inizio e data di fine sono obbligatorie.";
    public static final String MSG_RANGE_ORDER = "La data di inizio non puo' essere successiva alla data di fine.";
    public static final String MSG_DATE_EMPTY = "La data e' obbligatoria.";
    public static final String MSG_DATE_FORMAT = "Formato data non valido: atteso yyyy-MM-dd.";

    private final Clock clock;

    /** Usa Clock.systemDefaultZone(). */
    public DateValidator() {
        this(Clock.systemDefaultZone());
    }

    /**
     * @pre clock non null
     * @post validatore che usa clock per "oggi"
     * @param clock orologio di riferimento
     * @throws IllegalArgumentException se clock e' null
     */
    public DateValidator(Clock clock) {
        if (clock == null) {
            throw new IllegalArgumentException("clock non puo' essere null");
        }
        this.clock = clock;
    }

    /**
     * @pre nessuna
     * @post se ritorna, expirationDate >= oggi
     * @param expirationDate data di scadenza
     * @throws ValidationException se null o precedente a oggi
     */
    public void validateExpirationDate(LocalDate expirationDate) {
        if (expirationDate == null) {
            throw new ValidationException(MSG_EXPIRATION_NULL);
        }
        if (expirationDate.isBefore(LocalDate.now(clock))) {
            throw new ValidationException(MSG_EXPIRATION_PAST);
        }
    }

    /**
     * @pre nessuna
     * @post se ritorna, start <= end
     * @param start inizio intervallo
     * @param end fine intervallo (start == end ammesso)
     * @throws ValidationException se uno e' null o start > end
     */
    public void validateDateRange(LocalDate start, LocalDate end) {
        if (start == null || end == null) {
            throw new ValidationException(MSG_RANGE_NULL);
        }
        if (start.isAfter(end)) {
            throw new ValidationException(MSG_RANGE_ORDER);
        }
    }

    /**
     * Converte una data ISO yyyy-MM-dd.
     *
     * @pre nessuna
     * @post LocalDate non null
     * @param text testo da convertire
     * @return data parsata
     * @throws ValidationException se null/vuoto/blank o formato non valido
     */
    public LocalDate parse(String text) {
        if (text == null || text.isBlank()) {
            throw new ValidationException(MSG_DATE_EMPTY);
        }
        try {
            return LocalDate.parse(text.trim());
        } catch (DateTimeParseException e) {
            throw new ValidationException(MSG_DATE_FORMAT);
        }
    }
}
