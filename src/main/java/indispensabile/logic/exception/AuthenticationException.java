package indispensabile.logic.exception;

/**
 * Credenziali non valide o autenticazione fallita.
 * Scelta: eccezione UNCHECKED (extends RuntimeException), coerente con le altre eccezioni di dominio.
 * Il messaggio non deve rivelare se l'errore riguarda email o password.
 */
public class AuthenticationException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    /**
     * @pre nessuna
     * @post getMessage() == message
     * @param message descrizione generica dell'errore
     */
    public AuthenticationException(String message) {
        super(message);
    }

    /**
     * @pre nessuna
     * @post getCause() == cause
     * @param message descrizione generica dell'errore
     * @param cause causa originale
     */
    public AuthenticationException(String message, Throwable cause) {
        super(message, cause);
    }
}
