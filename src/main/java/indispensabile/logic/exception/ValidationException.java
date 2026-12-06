package indispensabile.logic.exception;

import java.util.Collections;
import java.util.List;

/**
 * Errore di validazione di dominio (input non conforme alle regole).
 * Scelta: eccezione UNCHECKED (extends RuntimeException), coerente con tutte le eccezioni di dominio.
 * Trasporta uno o piu' messaggi, esposti come lista immutabile.
 */
public class ValidationException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final List<String> errors;

    /**
     * @pre message != null
     * @post getErrors() contiene esattamente message
     * @param message messaggio di errore singolo
     */
    public ValidationException(String message) {
        super(message);
        this.errors = List.of(message == null ? "" : message);
    }

    /**
     * @pre errors != null
     * @post getErrors() e' una copia immutabile di errors; getMessage() e' la concatenazione con "; "
     * @param errors lista dei messaggi di errore
     * @throws NullPointerException se errors o un suo elemento e' null
     */
    public ValidationException(List<String> errors) {
        super(String.join("; ", errors));
        this.errors = List.copyOf(errors);
    }

    /**
     * @pre nessuna
     * @post lista non null, immutabile
     * @return copia immutabile dei messaggi di errore
     */
    public List<String> getErrors() {
        return Collections.unmodifiableList(errors);
    }
}
