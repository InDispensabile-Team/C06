package indispensabile.logic.exception;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneId;

/**
 * Account temporaneamente bloccato per brute-force (ODG_02).
 * Regola: al raggiungimento di {@value #MAX_FAILED_ATTEMPTS} tentativi errati consecutivi
 * (&gt;= 3) l'account e' bloccato per {@value #LOCKOUT_MINUTES} minuti.
 * Scelta: eccezione UNCHECKED (extends RuntimeException), coerente con le altre eccezioni di dominio.
 */
public class AccountLockedException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    /** Numero di tentativi errati consecutivi che attiva il blocco (&gt;=). */
    public static final int MAX_FAILED_ATTEMPTS = 3;

    /** Durata del blocco in minuti. */
    public static final int LOCKOUT_MINUTES = 15;

    private final LocalDateTime lockoutUntil;

    /**
     * @pre lockoutUntil != null
     * @post getLockoutUntil() == lockoutUntil
     * @param lockoutUntil istante di fine blocco
     * @throws NullPointerException se lockoutUntil e' null
     */
    public AccountLockedException(LocalDateTime lockoutUntil) {
        super("Account bloccato fino alle " + java.util.Objects.requireNonNull(lockoutUntil, "lockoutUntil"));
        this.lockoutUntil = lockoutUntil;
    }

    /**
     * @pre nessuna
     * @post risultato != null
     * @return istante di fine blocco
     */
    public LocalDateTime getLockoutUntil() {
        return lockoutUntil;
    }

    /**
     * @pre now != null
     * @post risultato &gt;= Duration.ZERO
     * @param now istante di riferimento
     * @return tempo residuo di blocco rispetto a now (zero se scaduto)
     */
    public Duration getRemaining(LocalDateTime now) {
        ZoneId zone = ZoneId.systemDefault();
        Duration d = Duration.between(now.atZone(zone), lockoutUntil.atZone(zone));
        return d.isNegative() ? Duration.ZERO : d;
    }


    /**
     * @pre nessuna
     * @post risultato &gt;= 0
     * @return minuti residui (arrotondati per eccesso) rispetto all'istante corrente
     */
    public long getRemainingMinutes() {
        long seconds = getRemaining(LocalDateTime.now()).getSeconds();
        return (seconds + 59) / 60;
    }
}
