package indispensabile.logic.exception;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Smoke test delle eccezioni di dominio (indispensabile.logic.exception). */
class DomainExceptionsTest {

    @Test
    void validationExceptionSingleAndMultipleMessages() {
        ValidationException single = new ValidationException("campo non valido");
        assertEquals("campo non valido", single.getMessage());
        assertEquals(List.of("campo non valido"), single.getErrors());
        assertThrows(UnsupportedOperationException.class, () -> single.getErrors().add("altro"));

        ValidationException nullMsg = new ValidationException((String) null);
        assertNull(nullMsg.getMessage());
        assertEquals(List.of(""), nullMsg.getErrors());

        List<String> mutable = new ArrayList<>(List.of("err1", "err2"));
        ValidationException multi = new ValidationException(mutable);
        mutable.add("mutato");
        assertEquals("err1; err2", multi.getMessage());
        assertEquals(List.of("err1", "err2"), multi.getErrors());

        assertThrows(NullPointerException.class, () -> new ValidationException((List<String>) null));
    }

    @Test
    void dataAccessAndAuthenticationExceptionsPreserveMessageAndCause() {
        Throwable cause = new IllegalStateException("root");

        DataAccessException dae1 = new DataAccessException("errore db");
        assertEquals("errore db", dae1.getMessage());
        assertNull(dae1.getCause());

        DataAccessException dae2 = new DataAccessException("errore db", cause);
        assertEquals("errore db", dae2.getMessage());
        assertSame(cause, dae2.getCause());

        AuthenticationException ae1 = new AuthenticationException("credenziali errate");
        assertEquals("credenziali errate", ae1.getMessage());
        assertNull(ae1.getCause());

        AuthenticationException ae2 = new AuthenticationException("credenziali errate", cause);
        assertEquals("credenziali errate", ae2.getMessage());
        assertSame(cause, ae2.getCause());
    }

    @Test
    void accountLockedExceptionRemainingDurationAndBoundary() {
        assertEquals(3, AccountLockedException.MAX_FAILED_ATTEMPTS);
        assertEquals(15, AccountLockedException.LOCKOUT_MINUTES);
        assertThrows(NullPointerException.class, () -> new AccountLockedException(null));

        LocalDateTime until = LocalDateTime.of(2030, 6, 10, 12, 15, 0);
        AccountLockedException ex = new AccountLockedException(until);
        assertEquals(until, ex.getLockoutUntil());
        assertTrue(ex.getMessage().contains("2030-06-10T12:15"));

        assertEquals(Duration.ofMinutes(15), ex.getRemaining(LocalDateTime.of(2030, 6, 10, 12, 0, 0)));
        assertEquals(Duration.ZERO, ex.getRemaining(LocalDateTime.of(2030, 6, 10, 12, 20, 0)));

        AccountLockedException future = new AccountLockedException(LocalDateTime.now().plusMinutes(5));
        assertTrue(future.getRemainingMinutes() >= 4 && future.getRemainingMinutes() <= 6);

        AccountLockedException past = new AccountLockedException(LocalDateTime.now().minusMinutes(5));
        assertEquals(0L, past.getRemainingMinutes());
    }
}
