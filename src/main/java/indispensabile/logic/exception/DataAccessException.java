package indispensabile.logic.exception;

/**
 * Errore di accesso ai dati, lanciato dal livello persistence (es. wrapping di SQLException
 * dopo rollback). Scelta: eccezione UNCHECKED (extends RuntimeException), coerente con le altre.
 */
public class DataAccessException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    /**
     * @pre nessuna
     * @post getMessage() == message
     * @param message descrizione dell'errore
     */
    public DataAccessException(String message) {
        super(message);
    }

    /**
     * @pre nessuna
     * @post getCause() == cause
     * @param message descrizione dell'errore
     * @param cause causa originale (conservata)
     */
    public DataAccessException(String message, Throwable cause) {
        super(message, cause);
    }
}
