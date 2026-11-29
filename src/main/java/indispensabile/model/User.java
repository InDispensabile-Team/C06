package indispensabile.model;

import java.time.LocalDateTime;
import org.mindrot.jbcrypt.BCrypt;

/**
 * Utente dell'applicazione. La password e' conservata solo come hash BCrypt.
 *
 * @invariant username/email non vuoti (dopo l'impostazione) && failedLoginAttempts >= 0
 */
public class User {
    private int id;
    private String username;
    private String email;
    private String password;
    private String dietPreference = "OMNIVORE";
    private String temporaryExclusions;
    private int failedLoginAttempts;
    private LocalDateTime lockoutUntil;
    private boolean onboardingCompleted;
    private String resetToken;
    private LocalDateTime resetTokenExpiry;

    public User() { }

    /**
     * @pre username/email validi, rawPassword non vuota
     * @post password e' l'hash BCrypt di rawPassword
     * @throws IllegalArgumentException se un vincolo e' violato
     */
    public User(String username, String email, String rawPassword) {
        setUsername(username);
        setEmail(email);
        setPassword(rawPassword);
    }

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }
    public String getUsername() { return username; }

    /** @throws IllegalArgumentException se nullo/vuoto */
    public void setUsername(String username) {
        if (username == null || username.isBlank()) {
            throw new IllegalArgumentException("username non puo' essere vuoto");
        }
        this.username = username.trim();
    }

    public String getEmail() { return email; }

    /** @pre email contiene '@' e non e' vuota @throws IllegalArgumentException altrimenti */
    public void setEmail(String email) {
        if (email == null || email.isBlank() || !email.contains("@")) {
            throw new IllegalArgumentException("email non valida");
        }
        this.email = email.trim();
    }

    /** @return hash BCrypt (usare solo per la persistenza) */
    public String getPassword() { return password; }

    /**
     * Calcola l'hash BCrypt della password in chiaro.
     *
     * @pre rawPassword non nulla/vuota
     * @post getPassword() e' un hash BCrypt
     * @throws IllegalArgumentException se nulla o vuota
     */
    public void setPassword(String rawPassword) {
        if (rawPassword == null || rawPassword.isEmpty()) {
            throw new IllegalArgumentException("password non puo' essere vuota");
        }
        this.password = BCrypt.hashpw(rawPassword, BCrypt.gensalt());
    }

    /**
     * Imposta l'hash letto dal DB, senza ulteriore hashing.
     *
     * @pre passwordHash non nullo/vuoto
     * @post getPassword() == passwordHash
     * @throws IllegalArgumentException se nullo o vuoto
     */
    public void setPasswordHash(String passwordHash) {
        if (passwordHash == null || passwordHash.isEmpty()) {
            throw new IllegalArgumentException("passwordHash non puo' essere vuoto");
        }
        this.password = passwordHash;
    }

    /**
     * @pre nessuna
     * @post nessuna modifica di stato
     * @return true se rawPassword corrisponde all'hash; false se null, hash assente o hash malformato
     */
    public boolean verifyPassword(String rawPassword) {
        if (rawPassword == null || password == null || password.isEmpty()) {
            return false;
        }
        try {
            return BCrypt.checkpw(rawPassword, password);
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    public String getDietPreference() { return dietPreference; }

    /** @throws IllegalArgumentException se nulla/vuota o &gt; 100 caratteri */
    public void setDietPreference(String dietPreference) {
        if (dietPreference == null || dietPreference.isBlank() || dietPreference.length() > 100) {
            throw new IllegalArgumentException("dietPreference non valida (non vuota, max 100 caratteri)");
        }
        this.dietPreference = dietPreference.trim();
    }

    /** @return esclusioni temporanee (nullable) */
    public String getTemporaryExclusions() { return temporaryExclusions; }
    public void setTemporaryExclusions(String temporaryExclusions) { this.temporaryExclusions = temporaryExclusions; }
    public int getFailedLoginAttempts() { return failedLoginAttempts; }

    /** @throws IllegalArgumentException se negativo */
    public void setFailedLoginAttempts(int failedLoginAttempts) {
        if (failedLoginAttempts < 0) {
            throw new IllegalArgumentException("failedLoginAttempts deve essere >= 0");
        }
        this.failedLoginAttempts = failedLoginAttempts;
    }

    /** @return fine blocco account (nullable) */
    public LocalDateTime getLockoutUntil() { return lockoutUntil; }
    public void setLockoutUntil(LocalDateTime lockoutUntil) { this.lockoutUntil = lockoutUntil; }
    public boolean isOnboardingCompleted() { return onboardingCompleted; }
    public void setOnboardingCompleted(boolean onboardingCompleted) { this.onboardingCompleted = onboardingCompleted; }
    public String getResetToken() { return resetToken; }
    public void setResetToken(String resetToken) { this.resetToken = resetToken; }
    public LocalDateTime getResetTokenExpiry() { return resetTokenExpiry; }
    public void setResetTokenExpiry(LocalDateTime resetTokenExpiry) { this.resetTokenExpiry = resetTokenExpiry; }

    /** Non include password ne' resetToken. */
    @Override
    public String toString() {
        return "User{id=" + id + ", username='" + username + "', email='" + email
                + "', dietPreference='" + dietPreference + "', onboardingCompleted=" + onboardingCompleted + "}";
    }
}
