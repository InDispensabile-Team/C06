package indispensabile.logic.validator;

import indispensabile.logic.exception.ValidationException;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Validatore di complessita' password (RNF_F_02, ODG_06).
 * Classe stateless e thread-safe: si usa tramite istanza (mockabile) con metodi non statici.
 * La password non viene mai loggata ne' inclusa nei messaggi.
 */
public class PasswordValidator {

    /** Lunghezza minima ammessa. */
    public static final int MIN_LENGTH = 8;

    /** Regex del set di caratteri speciali (RNF_F_02): !@#$%^&*()_+-=[]{};':"\|,.<>/? */
    public static final String SPECIAL_CHARS_REGEX = "[!@#$%^&*()_+\\-=\\[\\]{};':\"\\\\|,.<>/?]";

    public static final String MSG_MIN_LENGTH =
            "La password deve contenere almeno " + MIN_LENGTH + " caratteri.";
    public static final String MSG_UPPERCASE = "La password deve contenere almeno una lettera maiuscola.";
    public static final String MSG_DIGIT = "La password deve contenere almeno un numero.";
    public static final String MSG_SPECIAL = "La password deve contenere almeno un carattere speciale.";

    private static final Pattern UPPERCASE = Pattern.compile("[A-Z]");
    private static final Pattern DIGIT = Pattern.compile("[0-9]");
    private static final Pattern SPECIAL = Pattern.compile(SPECIAL_CHARS_REGEX);

    /**
     * Restituisce i messaggi delle regole violate, senza lanciare eccezioni.
     *
     * @pre nessuna (null ammesso)
     * @post lista non modificabile; vuota se la password e' valida; null o vuota violano tutte le regole
     * @param password password in chiaro (nullable)
     * @return messaggi italiani, uno per regola violata
     */
    public List<String> getViolations(String password) {
        List<String> violations = new ArrayList<>();
        String p = password == null ? "" : password;
        if (p.length() < MIN_LENGTH) {
            violations.add(MSG_MIN_LENGTH);
        }
        if (!UPPERCASE.matcher(p).find()) {
            violations.add(MSG_UPPERCASE);
        }
        if (!DIGIT.matcher(p).find()) {
            violations.add(MSG_DIGIT);
        }
        if (!SPECIAL.matcher(p).find()) {
            violations.add(MSG_SPECIAL);
        }
        return List.copyOf(violations);
    }

    /**
     * Valida la password.
     *
     * @pre nessuna (null ammesso)
     * @post se ritorna, la password rispetta tutte le regole
     * @param password password in chiaro (nullable)
     * @throws ValidationException con tutte le regole violate (getErrors())
     */
    public void validate(String password) {
        List<String> violations = getViolations(password);
        if (!violations.isEmpty()) {
            throw new ValidationException(violations);
        }
    }
}
