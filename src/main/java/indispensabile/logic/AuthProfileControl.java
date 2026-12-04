package indispensabile.logic;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import indispensabile.logic.exception.AccountLockedException;
import indispensabile.logic.exception.AuthenticationException;
import indispensabile.logic.exception.DataAccessException;
import indispensabile.logic.exception.ValidationException;
import indispensabile.logic.validator.PasswordValidator;
import indispensabile.model.Allergen;
import indispensabile.model.User;
import indispensabile.persistence.InDispensabileDAO;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import org.mindrot.jbcrypt.BCrypt;

/**
 * Controller di autenticazione e profilo (UC_GPR_*).
 * Lo userId e' sempre quello letto dalla sessione HTTP dalla Servlet.
 * Tutti i metodi sono implementati (registrazione, login con lockout, recupero/reset password,
 * profilo alimentare, esclusioni, onboarding).
 */
public class AuthProfileControl {

    /** Messaggio per utente inesistente in lettura profilo. */
    static final String MSG_USER_NOT_FOUND = "Utente non trovato";

    /** Costo BCrypt (ODG_06). */
    static final int BCRYPT_COST = 12;

    /** Hash BCrypt (cost 12) fittizio per equalizzare i tempi di login con email sconosciuta. */
    private static final String DUMMY_HASH = BCrypt.hashpw("test-dummy-value", BCrypt.gensalt(BCRYPT_COST));
    /** Validita' del token di reset password (minuti). */
    static final long RESET_TOKEN_MINUTES = 30;
    static final String MSG_INVALID_CREDENTIALS = "Email o password non corretti";
    static final String MSG_DUPLICATE_EMAIL = "Email gia' registrata";
    static final String MSG_INVALID_EMAIL = "Indirizzo email non valido";
    static final String MSG_INVALID_USERNAME = "Username obbligatorio (max 50 caratteri)";
    static final String MSG_INVALID_USER_ID = "Utente non valido";
    static final String MSG_INVALID_DIET = "Stile alimentare non valido";
    /** Messaggio unico per token assente, inesistente o scaduto (non rivela quale caso). */
    static final String MSG_INVALID_RESET_TOKEN = "Link di reimpostazione non valido o scaduto";
    static final int MAX_TEMPORARY_EXCLUSIONS_LENGTH = 1000;
    static final String DIETS_RESOURCE = "/diets.json";

    private static final int MAX_USERNAME_LENGTH = 50;
    private static final int MAX_ALLERGEN_LENGTH = 100;
    private static final int RESET_TOKEN_BYTES = 32;
    private static final Pattern EMAIL_PATTERN = Pattern.compile("^[^@\\s]++@[^@.\\s]++\\.[^@\\s]++$");
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final InDispensabileDAO dao;
    private final Clock clock;
    private final PasswordValidator passwordValidator = new PasswordValidator();
    private volatile List<String> dietCodes;

    /** Struttura JSON di diets.json (RNF_S_01), popolata da Gson via reflection. */
    private static final class DietsFile {
        private List<DietEntry> dietStyles;
    }

    private static final class DietEntry {
        private String code;
    }

    /**
     * @pre dao != null e clock != null
     * @post controller inizializzato
     * @throws IllegalArgumentException se una dipendenza e' null
     */
    public AuthProfileControl(InDispensabileDAO dao, Clock clock) {
        if (dao == null || clock == null) {
            throw new IllegalArgumentException("dao e clock non possono essere null");
        }
        this.dao = dao;
        this.clock = clock;
    }

    /**
     * Registra un nuovo utente (transazione user + balance + allergen, SC_GPR_01).
     *
     * @pre username, email e rawPassword non null
     * @post utente persistito con password jBCrypt e balance a 0.00
     * @throws indispensabile.logic.exception.ValidationException se dati o password non validi, o email duplicata
     * @throws indispensabile.logic.exception.DataAccessException in caso di errore DB
     */
    public User registerUser(String username, String email, String rawPassword, List<String> allergens) {
        String cleanUsername = username == null ? "" : username.trim();
        if (cleanUsername.isEmpty() || cleanUsername.length() > MAX_USERNAME_LENGTH) {
            throw new ValidationException(MSG_INVALID_USERNAME);
        }
        String cleanEmail = requireValidEmail(email);
        passwordValidator.validate(rawPassword);
        List<Allergen> allergenEntities = toAllergenEntities(allergens);
        if (dao.findUserByEmail(cleanEmail).isPresent()) {
            throw new ValidationException(MSG_DUPLICATE_EMAIL);
        }
        User user = new User();
        user.setUsername(cleanUsername);
        user.setEmail(cleanEmail);
        user.setPasswordHash(BCrypt.hashpw(rawPassword, BCrypt.gensalt(BCRYPT_COST)));
        // user + balance + allergeni in un'unica transazione (ODG_01); lista vuota = nessun allergene
        dao.registerUserWithAllergens(user, allergenEntities);
        return user;
    }

    /**
     * Autentica un utente con lockout brute-force (3 tentativi, 15 minuti).
     * Il terzo tentativo errato imposta il blocco e lancia gia' AccountLockedException.
     *
     * @pre email e rawPassword non null
     * @post failed_login_attempts e lockout_until azzerati se il login riesce
     * @throws indispensabile.logic.exception.AuthenticationException se credenziali errate
     * @throws indispensabile.logic.exception.AccountLockedException se account bloccato
     * @throws indispensabile.logic.exception.DataAccessException in caso di errore DB
     */
    public User login(String email, String rawPassword) {
        if (email == null || email.isBlank() || rawPassword == null || rawPassword.isEmpty()) {
            throw new AuthenticationException(MSG_INVALID_CREDENTIALS);
        }
        Optional<User> found = dao.findUserByEmail(email.trim());
        if (found.isEmpty()) {
            // anti-timing: stesso costo BCrypt del ramo "email nota" (nessuna enumerazione account)
            BCrypt.checkpw(rawPassword, DUMMY_HASH);
            throw new AuthenticationException(MSG_INVALID_CREDENTIALS);
        }
        User user = found.get();
        LocalDateTime now = LocalDateTime.now(clock);
        boolean stateToReset = user.getFailedLoginAttempts() != 0 || user.getLockoutUntil() != null;
        LocalDateTime lockoutUntil = user.getLockoutUntil();
        if (lockoutUntil != null && now.isBefore(lockoutUntil)) {
            throw new AccountLockedException(lockoutUntil);
        }
        if (lockoutUntil != null) {
            // blocco scaduto: il contatore riparte da zero
            user.setFailedLoginAttempts(0);
            user.setLockoutUntil(null);
        }
        if (!user.verifyPassword(rawPassword)) {
            registerFailedAttempt(user, now);
        }
        if (stateToReset) {
            user.setFailedLoginAttempts(0);
            user.setLockoutUntil(null);
            dao.saveUser(user);
        }
        return user;
    }

    /**
     * Genera token di reset password con scadenza.
     * Se l'email non e' registrata non succede nulla (nessuna rivelazione dell'esistenza dell'account).
     *
     * @pre email non null
     * @post reset_token e reset_token_expiry salvati se l'email esiste
     * @throws indispensabile.logic.exception.ValidationException se email non valida
     * @throws indispensabile.logic.exception.DataAccessException in caso di errore DB
     */
    public void requestPasswordReset(String email) {
        String cleanEmail = requireValidEmail(email);
        Optional<User> found = dao.findUserByEmail(cleanEmail);
        if (found.isEmpty()) {
            return;
        }
        byte[] raw = new byte[RESET_TOKEN_BYTES];
        SECURE_RANDOM.nextBytes(raw);
        User user = found.get();
        user.setResetToken(Base64.getUrlEncoder().withoutPadding().encodeToString(raw));
        user.setResetTokenExpiry(LocalDateTime.now(clock).plusMinutes(RESET_TOKEN_MINUTES));
        dao.saveUser(user);
    }

    /**
     * Imposta una nuova password tramite token.
     *
     * @pre token e newPassword non null
     * @post password aggiornata (jBCrypt) e token invalidato
     * @throws indispensabile.logic.exception.ValidationException se token null/blank/inesistente/scaduto
     *         (stesso messaggio generico {@link #MSG_INVALID_RESET_TOKEN}) o password debole
     * @throws indispensabile.logic.exception.DataAccessException in caso di errore DB
     */
    public void resetPassword(String token, String newPassword) {
        if (token == null || token.isBlank()) {
            throw new ValidationException(MSG_INVALID_RESET_TOKEN);
        }
        User user = dao.findUserByResetToken(token.trim())
                .orElseThrow(() -> new ValidationException(MSG_INVALID_RESET_TOKEN));
        LocalDateTime expiry = user.getResetTokenExpiry();
        if (expiry == null || !expiry.isAfter(LocalDateTime.now(clock))) {
            throw new ValidationException(MSG_INVALID_RESET_TOKEN);
        }
        passwordValidator.validate(newPassword);
        dao.resetPasswordAndClearToken(user.getId(),
                BCrypt.hashpw(newPassword, BCrypt.gensalt(BCRYPT_COST)));
    }

    /**
     * Restituisce il profilo alimentare dell'utente di sessione.
     *
     * @pre userId > 0 (da sessione)
     * @post nessuna modifica di stato
     * @throws indispensabile.logic.exception.AuthenticationException se utente inesistente
     * @throws indispensabile.logic.exception.DataAccessException in caso di errore DB
     */
    public User getDietaryProfile(int userId) {
        return dao.findUserById(userId)
                .orElseThrow(() -> new AuthenticationException(MSG_USER_NOT_FOUND));
    }

    /**
     * Aggiorna lo stile alimentare (valori letti da diets.json, RNF_S_01).
     *
     * @pre userId > 0, dietPreference presente in diets.json
     * @post user.diet_preference aggiornato
     * @throws indispensabile.logic.exception.ValidationException se stile non valido
     * @throws indispensabile.logic.exception.DataAccessException in caso di errore DB
     */
    public void updateDietPreference(int userId, String dietPreference) {
        requireValidUserId(userId);
        if (!isValidDietStyle(dietPreference)) {
            throw new ValidationException(MSG_INVALID_DIET);
        }
        dao.updateDietPreference(userId, dietPreference.trim());
    }

    /**
     * Segna completato l'onboarding dell'utente di sessione (idempotente).
     *
     * @pre userId > 0 (da sessione)
     * @post user.onboarding_completed = TRUE
     * @throws indispensabile.logic.exception.ValidationException se userId non valido
     * @throws indispensabile.logic.exception.DataAccessException se utente inesistente o errore DB
     */
    public void completeOnboarding(int userId) {
        requireValidUserId(userId);
        dao.setOnboardingCompleted(userId);
    }

    /**
     * Imposta allergeni permanenti ed esclusioni temporanee.
     *
     * Gli allergeni sono normalizzati come in registrazione (trim, scarto blank, deduplica);
     * una lista null o vuota rimuove tutti gli allergeni. Le esclusioni temporanee null/blank sono
     * normalizzate a {@code null} (colonna NULL = nessuna esclusione; la Facade IA in tal caso
     * ripiega sul profilo); altrimenti sono salvate con trim.
     *
     * @pre userId > 0 (da sessione)
     * @post allergeni sostituiti e temporary_exclusions aggiornate (atomico)
     * @throws indispensabile.logic.exception.ValidationException se valori non validi
     * @throws indispensabile.logic.exception.DataAccessException in caso di errore DB
     */
    public void setExclusions(int userId, List<String> allergens, String temporaryExclusions) {
        requireValidUserId(userId);
        List<Allergen> entities = toAllergenEntities(allergens);
        String exclusions = temporaryExclusions == null || temporaryExclusions.isBlank()
                ? null : temporaryExclusions.trim();
        if (exclusions != null && exclusions.length() > MAX_TEMPORARY_EXCLUSIONS_LENGTH) {
            throw new ValidationException("Esclusioni temporanee troppo lunghe");
        }
        dao.replaceAllergensAndExclusions(userId, entities, exclusions);
    }

    /**
     * Restituisce gli allergeni dell'utente.
     *
     * @pre userId > 0
     * @post nessuna modifica di stato
     * @throws indispensabile.logic.exception.ValidationException se userId non valido
     * @throws indispensabile.logic.exception.DataAccessException in caso di errore DB
     */
    public List<Allergen> getUserAllergens(int userId) {
        if (userId <= 0) {
            throw new ValidationException(MSG_INVALID_USER_ID);
        }
        return dao.findAllergensByUser(userId);
    }

    /**
     * Codici degli stili alimentari letti da diets.json (RNF_S_01 / ODG_05), mai hardcodati.
     *
     * @pre nessuna
     * @post lista non modificabile e non vuota
     * @throws DataAccessException se diets.json manca o non e' valido
     */
    public List<String> getDietStyleCodes() {
        List<String> codes = dietCodes;
        if (codes == null) {
            codes = loadDietCodes();
            dietCodes = codes;
        }
        return codes;
    }

    /**
     * Verifica che lo stile alimentare sia presente in diets.json.
     *
     * @pre nessuna (null ammesso)
     * @post nessuna modifica di stato
     * @return true se lo stile e' presente
     * @throws DataAccessException se diets.json manca o non e' valido
     */
    public boolean isValidDietStyle(String dietPreference) {
        return dietPreference != null && getDietStyleCodes().contains(dietPreference.trim());
    }

    private void registerFailedAttempt(User user, LocalDateTime now) {
        int attempts = user.getFailedLoginAttempts() + 1;
        user.setFailedLoginAttempts(attempts);
        if (attempts >= AccountLockedException.MAX_FAILED_ATTEMPTS) {
            user.setLockoutUntil(now.plusMinutes(AccountLockedException.LOCKOUT_MINUTES));
        }
        dao.saveUser(user);
        if (user.getLockoutUntil() != null) {
            throw new AccountLockedException(user.getLockoutUntil());
        }
        throw new AuthenticationException(MSG_INVALID_CREDENTIALS);
    }

    private static void requireValidUserId(int userId) {
        if (userId <= 0) {
            throw new ValidationException(MSG_INVALID_USER_ID);
        }
    }

    private static String requireValidEmail(String email) {
        String clean = email == null ? "" : email.trim();
        if (!EMAIL_PATTERN.matcher(clean).matches()) {
            throw new ValidationException(MSG_INVALID_EMAIL);
        }
        return clean;
    }

    private static List<Allergen> toAllergenEntities(List<String> names) {
        Set<String> unique = new LinkedHashSet<>();
        if (names != null) {
            for (String n : names) {
                String clean = n == null ? "" : n.trim();
                if (clean.length() > MAX_ALLERGEN_LENGTH) {
                    throw new ValidationException("Nome allergene troppo lungo");
                }
                if (!clean.isEmpty()) {
                    unique.add(clean);
                }
            }
        }
        List<Allergen> out = new ArrayList<>();
        for (String n : unique) {
            Allergen a = new Allergen();
            a.setName(n);
            out.add(a);
        }
        return out;
    }

    private static List<String> loadDietCodes() {
        try (InputStream in = AuthProfileControl.class.getResourceAsStream(DIETS_RESOURCE)) {
            if (in == null) {
                throw new DataAccessException("diets.json non trovato");
            }
            try (Reader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
                DietsFile file = new Gson().fromJson(reader, DietsFile.class);
                List<String> codes = new ArrayList<>();
                if (file != null && file.dietStyles != null) {
                    for (DietEntry e : file.dietStyles) {
                        if (e != null && e.code != null && !e.code.isBlank()) {
                            codes.add(e.code.trim());
                        }
                    }
                }
                if (codes.isEmpty()) {
                    throw new DataAccessException("diets.json non contiene stili alimentari");
                }
                return List.copyOf(codes);
            }
        } catch (IOException | JsonParseException e) {
            throw new DataAccessException("diets.json non valido", e);
        }
    }
}
