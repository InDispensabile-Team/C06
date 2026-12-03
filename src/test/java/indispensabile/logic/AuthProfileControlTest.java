package indispensabile.logic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import indispensabile.logic.exception.AccountLockedException;
import indispensabile.logic.exception.AuthenticationException;
import indispensabile.logic.exception.DataAccessException;
import indispensabile.logic.exception.ValidationException;
import indispensabile.model.Allergen;
import indispensabile.model.User;
import indispensabile.persistence.InDispensabileDAO;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mindrot.jbcrypt.BCrypt;

/**
 * Test unitari di {@link AuthProfileControl} (UC_GPR_*, ODG_02, ODG_06, RNF_S_01) con DAO mockato e Clock mutabile.
 *
 * <p><b>Category Partition - registerUser / PasswordValidator</b>
 * <ul>
 *   <li>Lunghezza password: {7 (boundary, invalida), 8 (boundary, valida), &gt;8}</li>
 *   <li>Maiuscola: {assente, presente}; Numero: {assente, presente}; Speciale: {assente, presente}</li>
 *   <li>Username: {null, vuoto/blank, valido, &gt;50 caratteri}</li>
 *   <li>Email: {null, vuota, senza '@', senza dominio, con spazi, valida}</li>
 *   <li>Email duplicata: {assente, gia' registrata}</li>
 *   <li>Allergeni: {null, lista vuota, solo blank, con blank, con duplicati, validi}</li>
 *   <li>Vincoli: password valida solo se tutte e 4 le regole sono rispettate; saveAllergens solo se
 *       dopo normalizzazione (trim, scarto blank, deduplica) resta almeno un allergene.</li>
 * </ul>
 *
 * <p><b>Category Partition - login (tentativi falliti)</b>
 * <ul>
 *   <li>Tentativo errato n. {1, 2, 3 (boundary: lockout now+15min), 4 prima della scadenza (bloccato)}</li>
 *   <li>Stato blocco: {nessuno, attivo (now &lt; lockoutUntil), scaduto esatto (now == lockoutUntil), scaduto +15min}</li>
 *   <li>Vincolo: con blocco attivo la password non viene verificata e nulla viene salvato.</li>
 * </ul>
 *
 * <p><b>Category Partition - stili alimentari (diets.json)</b>
 * <ul>
 *   <li>Valore: {codice presente nel file, codice assente, null, vuoto, codice con spazi attorno, minuscolo}</li>
 *   <li>Vincolo: i codici validi sono letti dal file, mai hardcodati nel controller.</li>
 * </ul>
 * Le password usate sono valori fittizi e innocui.
 */
class AuthProfileControlTest {

    private static final String RAW_PASSWORD = "Test-dummy1!";
    /** Hash a costo ridotto pre-calcolato una sola volta: BCrypt cost 12 e' troppo lento per i test di login. */
    private static final String FAST_HASH = BCrypt.hashpw(RAW_PASSWORD, BCrypt.gensalt(4));
    private static final String EMAIL = "mario@example.test";
    private static final LocalDateTime T0 = LocalDateTime.of(2026, 1, 1, 12, 0, 0);

    /** Clock mutabile, mai attese reali. */
    private static final class MutableClock extends Clock {
        private Instant now = T0.toInstant(ZoneOffset.UTC);

        void set(LocalDateTime t) {
            now = t.toInstant(ZoneOffset.UTC);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }

    private InDispensabileDAO dao;
    private MutableClock clock;
    private AuthProfileControl control;

    @BeforeEach
    void setUp() {
        dao = mock(InDispensabileDAO.class);
        clock = new MutableClock();
        control = new AuthProfileControl(dao, clock);
    }

    // ---------- helper ----------

    private static User userWith(int attempts, LocalDateTime lockoutUntil) {
        User u = new User();
        u.setId(7);
        u.setUsername("mario");
        u.setEmail(EMAIL);
        u.setPasswordHash(FAST_HASH);
        u.setFailedLoginAttempts(attempts);
        u.setLockoutUntil(lockoutUntil);
        return u;
    }

    private User stubUser(User u) {
        when(dao.findUserByEmail(EMAIL)).thenReturn(Optional.of(u));
        return u;
    }

    private User savedUser() {
        ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
        verify(dao).saveUser(captor.capture());
        return captor.getValue();
    }

    private void assertNoUserSaved() {
        verify(dao, never()).saveUser(any());
    }

    // ---------- registerUser / PasswordValidator ----------

    static Stream<Arguments> invalidPasswords() {
        return Stream.of(
                Arguments.of("Ab1!xyz", "7 caratteri (boundary)"),
                Arguments.of("test-dummy1!", "senza maiuscola"),
                Arguments.of("Test-dummyy!", "senza numero"),
                Arguments.of("Testdummy12", "senza speciale"),
                Arguments.of("", "vuota"),
                Arguments.of(null, "null"));
    }

    @ParameterizedTest(name = "[{index}] password invalida: {1}")
    @MethodSource("invalidPasswords")
    void registerUserRejectsInvalidPassword(String password, String description) {
        assertThrows(ValidationException.class,
                () -> control.registerUser("mario", EMAIL, password, List.of()), description);
        assertNoUserSaved();
    }

    @ParameterizedTest(name = "[{index}] password valida: {0}")
    @ValueSource(strings = {"Abcdef1!", "Test-dummy1!", "Zz9#zzzzzzzzzzzzzz"})
    void registerUserAcceptsValidPassword(String password) {
        when(dao.findUserByEmail(EMAIL)).thenReturn(Optional.empty());

        User created = control.registerUser("mario", EMAIL, password, null);

        assertEquals("mario", created.getUsername());
        assertTrue(created.verifyPassword(password));
    }

    @ParameterizedTest(name = "[{index}] username=''{0}'' email=''{1}''")
    @CsvSource(value = {
            "NIL,mario@example.test",
            "'',mario@example.test",
            "'   ',mario@example.test",
            "mario,NIL",
            "mario,''",
            "mario,'   '",
            "mario,mario.example.test",
            "mario,mario@",
            "mario,@example.test",
            "mario,mario@example",
            "mario,'ma rio@example.test'"
    }, nullValues = "NIL")
    void registerUserRejectsInvalidUsernameOrEmail(String username, String email) {
        assertThrows(ValidationException.class,
                () -> control.registerUser(username, email, RAW_PASSWORD, List.of()));
        assertNoUserSaved();
    }

    @ParameterizedTest(name = "[{index}] lunghezza username={0}")
    @CsvSource({"50,true", "51,false"})
    void registerUserUsernameLengthBoundary(int length, boolean accepted) {
        when(dao.findUserByEmail(EMAIL)).thenReturn(Optional.empty());
        String username = "u".repeat(length);

        if (accepted) {
            assertEquals(username, control.registerUser(username, EMAIL, RAW_PASSWORD, List.of()).getUsername());
        } else {
            assertThrows(ValidationException.class,
                    () -> control.registerUser(username, EMAIL, RAW_PASSWORD, List.of()));
            assertNoUserSaved();
        }
    }

    @Test
    void registerUserRejectsDuplicateEmail() {
        stubUser(userWith(0, null));

        ValidationException ex = assertThrows(ValidationException.class,
                () -> control.registerUser("altro", EMAIL, RAW_PASSWORD, List.of()));

        assertEquals(AuthProfileControl.MSG_DUPLICATE_EMAIL, ex.getMessage());
        assertNoUserSaved();
    }

    @Test
    void registerUserStoresBcryptHashCost12NeverPlaintext() {
        when(dao.findUserByEmail(EMAIL)).thenReturn(Optional.empty());

        control.registerUser("  mario  ", "  " + EMAIL + "  ", RAW_PASSWORD, List.of());

        User saved = savedUser();
        assertTrue(saved.getPassword().startsWith("$2a$12$"));
        assertFalse(saved.getPassword().contains(RAW_PASSWORD));
        assertTrue(BCrypt.checkpw(RAW_PASSWORD, saved.getPassword()));
        assertEquals("mario", saved.getUsername());
        assertEquals(EMAIL, saved.getEmail());
    }

    static Stream<Arguments> allergenInputs() {
        return Stream.of(
                Arguments.of(null, List.of()),
                Arguments.of(List.of(), List.of()),
                Arguments.of(Arrays.asList("", "   ", null), List.of()),
                Arguments.of(Arrays.asList("Glutine", "  ", "Lattosio"), List.of("Glutine", "Lattosio")),
                Arguments.of(List.of("Glutine", " Glutine ", "Glutine"), List.of("Glutine")),
                Arguments.of(List.of("Arachidi"), List.of("Arachidi")));
    }

    @ParameterizedTest(name = "[{index}] allergeni {0}")
    @MethodSource("allergenInputs")
    void registerUserNormalizesAllergensAndSavesOnlyIfPresent(List<String> input, List<String> expectedNames) {
        when(dao.findUserByEmail(EMAIL)).thenReturn(Optional.empty());

        control.registerUser("mario", EMAIL, RAW_PASSWORD, input);

        if (expectedNames.isEmpty()) {
            verify(dao, never()).saveAllergens(anyInt(), anyList());
        } else {
            @SuppressWarnings("unchecked")
            ArgumentCaptor<List<Allergen>> captor = ArgumentCaptor.forClass(List.class);
            verify(dao).saveAllergens(anyInt(), captor.capture());
            List<String> names = captor.getValue().stream().map(Allergen::getName).toList();
            assertEquals(expectedNames, names);
        }
    }

    @Test
    void registerUserRejectsTooLongAllergen() {
        when(dao.findUserByEmail(EMAIL)).thenReturn(Optional.empty());
        List<String> tooLong = List.of("a".repeat(101));

        assertThrows(ValidationException.class, () -> control.registerUser("mario", EMAIL, RAW_PASSWORD, tooLong));
        assertNoUserSaved();
    }

    @Test
    void registerUserPropagatesDataAccessException() {
        when(dao.findUserByEmail(EMAIL)).thenThrow(new DataAccessException("db down"));

        assertThrows(DataAccessException.class,
                () -> control.registerUser("mario", EMAIL, RAW_PASSWORD, List.of()));
    }

    // ---------- login ----------

    @ParameterizedTest(name = "[{index}] email=''{0}'' password=''{1}''")
    @CsvSource(value = {"NIL,x", "'',x", "'  ',x", "mario@example.test,NIL", "mario@example.test,''"},
            nullValues = "NIL")
    void loginRejectsMissingCredentials(String email, String password) {
        assertThrows(AuthenticationException.class, () -> control.login(email, password));
        assertNoUserSaved();
    }

    @Test
    void loginRejectsUnknownEmail() {
        when(dao.findUserByEmail(EMAIL)).thenReturn(Optional.empty());

        AuthenticationException ex = assertThrows(AuthenticationException.class,
                () -> control.login(EMAIL, RAW_PASSWORD));

        assertEquals(AuthProfileControl.MSG_INVALID_CREDENTIALS, ex.getMessage());
    }

    @Test
    void loginSuccessWithCleanStateDoesNotSave() {
        User u = stubUser(userWith(0, null));

        User result = control.login(" " + EMAIL + " ", RAW_PASSWORD);

        assertSame(u, result);
        assertNoUserSaved();
    }

    @Test
    void loginSuccessResetsPartialFailedAttempts() {
        stubUser(userWith(2, null));

        control.login(EMAIL, RAW_PASSWORD);

        User saved = savedUser();
        assertEquals(0, saved.getFailedLoginAttempts());
        assertNull(saved.getLockoutUntil());
    }

    /** Tentativo errato n. 1, 2 (AuthenticationException) e 3 (lockout now+15min, AccountLockedException). */
    @ParameterizedTest(name = "[{index}] tentativo errato n. {0}")
    @CsvSource({"1,false", "2,false", "3,true"})
    void loginWrongPasswordAttemptsBoundary(int attemptNumber, boolean lockout) {
        User u = stubUser(userWith(attemptNumber - 1, null));

        if (lockout) {
            AccountLockedException ex = assertThrows(AccountLockedException.class,
                    () -> control.login(EMAIL, "Wrong-dummy9!"));
            assertEquals(T0.plusMinutes(15), ex.getLockoutUntil());
            assertEquals(T0.plusMinutes(15), u.getLockoutUntil());
        } else {
            assertThrows(AuthenticationException.class, () -> control.login(EMAIL, "Wrong-dummy9!"));
            assertNull(u.getLockoutUntil());
        }

        assertEquals(attemptNumber, savedUser().getFailedLoginAttempts());
    }

    /** Tentativo n. 4 prima della scadenza: bloccato senza verificare la password, per password corretta o errata. */
    @ParameterizedTest(name = "[{index}] 4o tentativo password=''{0}''")
    @ValueSource(strings = {RAW_PASSWORD, "Wrong-dummy9!"})
    void loginFourthAttemptWhileLockedDoesNotCheckPassword(String password) {
        User spied = spy(userWith(3, T0.plusMinutes(10)));
        stubUser(spied);

        AccountLockedException ex = assertThrows(AccountLockedException.class,
                () -> control.login(EMAIL, password));

        assertEquals(T0.plusMinutes(10), ex.getLockoutUntil());
        verify(spied, never()).verifyPassword(any());
        assertNoUserSaved();
    }

    @Test
    void loginLockedUntilOneSecondBeforeExpiryStillLocked() {
        stubUser(userWith(3, T0.plusMinutes(15)));
        clock.set(T0.plusMinutes(15).minusSeconds(1));

        assertThrows(AccountLockedException.class, () -> control.login(EMAIL, RAW_PASSWORD));
        assertNoUserSaved();
    }

    /** Boundary: now == lockoutUntil e now dopo 15 minuti => login riuscito e stato azzerato. */
    @ParameterizedTest(name = "[{index}] clock = lockoutUntil + {0}s")
    @ValueSource(longs = {0, 1, 900})
    void loginAfterLockoutExpiryResetsState(long secondsAfter) {
        LocalDateTime lockoutUntil = T0.plusMinutes(15);
        User u = stubUser(userWith(3, lockoutUntil));
        clock.set(lockoutUntil.plusSeconds(secondsAfter));

        User result = control.login(EMAIL, RAW_PASSWORD);

        assertSame(u, result);
        User saved = savedUser();
        assertEquals(0, saved.getFailedLoginAttempts());
        assertNull(saved.getLockoutUntil());
    }

    @Test
    void loginWrongPasswordAfterExpiryRestartsFromOne() {
        LocalDateTime lockoutUntil = T0.plusMinutes(15);
        User u = stubUser(userWith(3, lockoutUntil));
        clock.set(lockoutUntil.plusMinutes(1));

        assertThrows(AuthenticationException.class, () -> control.login(EMAIL, "Wrong-dummy9!"));

        assertEquals(1, savedUser().getFailedLoginAttempts());
        assertNull(u.getLockoutUntil());
    }

    @Test
    void loginPropagatesDataAccessException() {
        when(dao.findUserByEmail(EMAIL)).thenThrow(new DataAccessException("db down"));

        assertThrows(DataAccessException.class, () -> control.login(EMAIL, RAW_PASSWORD));
    }

    // ---------- requestPasswordReset ----------

    @Test
    void requestPasswordResetGeneratesTokenWithThirtyMinutesExpiry() {
        User u = stubUser(userWith(0, null));

        control.requestPasswordReset(" " + EMAIL + " ");

        User saved = savedUser();
        assertSame(u, saved);
        assertTrue(saved.getResetToken().length() >= 43);
        assertEquals(T0.plusMinutes(30), saved.getResetTokenExpiry());
    }

    @Test
    void requestPasswordResetUnknownEmailIsSilent() {
        when(dao.findUserByEmail(EMAIL)).thenReturn(Optional.empty());

        control.requestPasswordReset(EMAIL);

        verify(dao).findUserByEmail(EMAIL);
        assertNoUserSaved();
    }

    @ParameterizedTest(name = "[{index}] email=''{0}''")
    @CsvSource(value = {"NIL", "''", "'  '", "nodomain", "a@b", "a b@c.it"}, nullValues = "NIL")
    void requestPasswordResetRejectsInvalidEmail(String email) {
        assertThrows(ValidationException.class, () -> control.requestPasswordReset(email));
        assertNoUserSaved();
    }

    @Test
    void requestPasswordResetPropagatesDataAccessException() {
        when(dao.findUserByEmail(EMAIL)).thenThrow(new DataAccessException("db down"));

        assertThrows(DataAccessException.class, () -> control.requestPasswordReset(EMAIL));
    }

    // ---------- getUserAllergens ----------

    @ParameterizedTest(name = "[{index}] userId={0}")
    @ValueSource(ints = {-1, 0, Integer.MIN_VALUE})
    void getUserAllergensRejectsNonPositiveUserId(int userId) {
        assertThrows(ValidationException.class, () -> control.getUserAllergens(userId));
        verify(dao, never()).findAllergensByUser(anyInt());
    }

    @ParameterizedTest(name = "[{index}] userId={0}")
    @ValueSource(ints = {1, 42})
    void getUserAllergensReturnsDaoList(int userId) {
        Allergen a = new Allergen();
        a.setName("Glutine");
        when(dao.findAllergensByUser(userId)).thenReturn(List.of(a));

        List<Allergen> result = control.getUserAllergens(userId);

        assertEquals(List.of(a), result);
    }

    @Test
    void getUserAllergensPropagatesDataAccessException() {
        when(dao.findAllergensByUser(1)).thenThrow(new DataAccessException("db down"));

        assertThrows(DataAccessException.class, () -> control.getUserAllergens(1));
    }

    // ---------- diets.json ----------

    @Test
    void dietStyleCodesAreReadFromFile() {
        List<String> codes = control.getDietStyleCodes();

        assertTrue(codes.containsAll(List.of("OMNIVORE", "VEGETARIAN", "VEGAN", "MEDITERRANEAN",
                "HEALTHY", "KETOGENIC")));
        assertSame(codes, control.getDietStyleCodes());
    }

    @Test
    void dietStyleCodesAreUnmodifiable() {
        List<String> codes = control.getDietStyleCodes();

        assertThrows(UnsupportedOperationException.class, () -> codes.add("X"));
    }

    @ParameterizedTest(name = "[{index}] stile=''{0}'' valido={1}")
    @CsvSource(value = {
            "OMNIVORE,true", "VEGAN,true", "KETOGENIC,true",
            "' VEGAN ',true",
            "PALEO,false", "vegan,false", "'',false", "'  ',false", "NIL,false"
    }, nullValues = "NIL")
    void isValidDietStylePartitions(String style, boolean expected) {
        assertEquals(expected, control.isValidDietStyle(style));
    }

    @Test
    void everyCodeFromFileIsValid() {
        for (String code : control.getDietStyleCodes()) {
            assertTrue(control.isValidDietStyle(code), code);
        }
    }

    // ---------- costruttore e metodi TODO ----------

    @Test
    void constructorRejectsNullDependencies() {
        assertThrows(IllegalArgumentException.class, () -> new AuthProfileControl(null, clock));
        assertThrows(IllegalArgumentException.class, () -> new AuthProfileControl(dao, null));
    }

    @Test
    void todoMethodsThrowUnsupportedOperation() {
        List<org.junit.jupiter.api.function.Executable> calls = List.of(
                () -> control.resetPassword("test-dummy-token", RAW_PASSWORD),
                () -> control.getDietaryProfile(1),
                () -> control.updateDietPreference(1, "VEGAN"),
                () -> control.setExclusions(1, List.of(), ""));
        for (org.junit.jupiter.api.function.Executable call : calls) {
            UnsupportedOperationException ex = assertThrows(UnsupportedOperationException.class, call);
            assertEquals("TODO Onda 1", ex.getMessage());
        }
    }
}
