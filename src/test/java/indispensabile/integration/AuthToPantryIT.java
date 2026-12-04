package indispensabile.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import indispensabile.logic.AuthProfileControl;
import indispensabile.logic.PantryControl;
import indispensabile.logic.exception.AccountLockedException;
import indispensabile.logic.exception.AuthenticationException;
import indispensabile.logic.exception.DataAccessException;
import indispensabile.logic.exception.ValidationException;
import indispensabile.model.Allergen;
import indispensabile.model.PantryItem;
import indispensabile.model.User;
import indispensabile.persistence.DBConnection;
import indispensabile.persistence.InDispensabileDAO;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mindrot.jbcrypt.BCrypt;

/**
 * Integration test (Test Plan 6.2, flusso trasversale GPR -> GDP) su H2 in-memory reale
 * (schema.sql + seed.sql) con DBConnection, InDispensabileDAO, AuthProfileControl e
 * PantryControl REALI (nessun mock). Ogni test usa un database in-memory dedicato (nome univoco,
 * stessi parametri dell'URL di test standard) quindi e' isolato; il Clock e' fisso.
 *
 * <p>Classi di equivalenza:
 * <ul>
 *   <li>Registrazione: allergeni {nessuno, uno, piu' di uno}; email {nuova, duplicata}.</li>
 *   <li>Login: tentativi errati {1, 2, 3 (lockout), 4+ durante il lockout}; password {corretta, errata};
 *       istante {prima di lockout_until, dopo lockout_until}.</li>
 *   <li>Dieta: {valida da diets.json, non valida}; esclusioni: {allergeni sostituiti, vuoti}.</li>
 *   <li>Dispensa: quantita' {&gt;0, 0, &lt;0}; scadenza {passata, oggi, futura}.</li>
 * </ul>
 */
class AuthToPantryIT {

    private static final String PWD = "Test-Dummy-1!";
    private static final String WRONG_PWD = "Wrong-Dummy-9!";
    /** Istante fisso: 2026-06-15T10:00:00Z. */
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-06-15T10:00:00Z"), ZoneOffset.UTC);
    private static final LocalDate TODAY = LocalDate.now(CLOCK);

    private DBConnection db;
    private InDispensabileDAO dao;
    private AuthProfileControl auth;
    private PantryControl pantry;

    @BeforeEach
    void setUp() {
        String url = "jdbc:h2:mem:it" + UUID.randomUUID().toString().replace("-", "")
                + ";MODE=MySQL;DATABASE_TO_LOWER=TRUE;NON_KEYWORDS=USER;DB_CLOSE_DELAY=-1";
        db = new DBConnection(url, "sa", "");
        dao = new InDispensabileDAO(db);
        auth = new AuthProfileControl(dao, CLOCK);
        pantry = new PantryControl(dao, CLOCK);
    }

    private long count(String sql, Object... params) throws SQLException {
        try (Connection c = db.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            for (int i = 0; i < params.length; i++) {
                ps.setObject(i + 1, params[i]);
            }
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getLong(1);
            }
        }
    }

    private User register(String email, List<String> allergens) {
        return auth.registerUser("tester", email, PWD, allergens);
    }

    private static List<String> names(List<Allergen> list) {
        return list.stream().map(Allergen::getName).sorted().collect(Collectors.toList());
    }

    // ---------- 1. Registrazione SC_GPR_01 ----------

    @Test
    void registration_createsUserAllergensAndZeroBalance() throws SQLException {
        User u = register("reg@example.test", List.of("Glutine", "Lattosio"));
        int id = u.getId();
        assertTrue(id > 0);

        String stored;
        try (Connection c = db.getConnection();
             PreparedStatement ps = c.prepareStatement("SELECT password FROM `user` WHERE id = ?")) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                assertTrue(rs.next());
                stored = rs.getString(1);
            }
        }
        assertNotNull(stored);
        assertTrue(stored.startsWith("$2"), "password deve essere hash BCrypt");
        assertFalse(stored.contains(PWD));
        assertTrue(BCrypt.checkpw(PWD, stored));

        assertEquals(2, count("SELECT COUNT(*) FROM allergen WHERE user_id = ?", id));
        assertEquals(1, count("SELECT COUNT(*) FROM balance WHERE user_id = ?", id));
        assertEquals(0.0, dao.findBalanceByUser(id).orElseThrow().getTotalSpent(), 0.0001);
        assertEquals(List.of("Glutine", "Lattosio"), names(dao.findAllergensByUser(id)));
    }

    @Test
    void registration_withoutAllergens_stillCreatesBalance() throws SQLException {
        User u = register("noall@example.test", List.of());
        assertEquals(0, count("SELECT COUNT(*) FROM allergen WHERE user_id = ?", u.getId()));
        assertEquals(1, count("SELECT COUNT(*) FROM balance WHERE user_id = ?", u.getId()));
    }

    @Test
    void registration_duplicateEmail_isRejectedWithoutSideEffects() throws SQLException {
        register("dup@example.test", List.of("Soia"));
        assertThrows(ValidationException.class, () -> register("dup@example.test", List.of("Uova")));
        assertEquals(1, count("SELECT COUNT(*) FROM `user` WHERE email = ?", "dup@example.test"));
        assertEquals(1, count("SELECT COUNT(*) FROM allergen WHERE name = ?", "Soia"));
        assertEquals(0, count("SELECT COUNT(*) FROM allergen WHERE name = ?", "Uova"));
    }

    @Test
    void registration_allergenInsertFailure_rollsBackUserBalanceAndAllergens() throws SQLException {
        long users = count("SELECT COUNT(*) FROM `user`");
        long balances = count("SELECT COUNT(*) FROM balance");
        long allergens = count("SELECT COUNT(*) FROM allergen");

        User u = new User();
        u.setUsername("fault");
        u.setEmail("fault@example.test");
        u.setPasswordHash(BCrypt.hashpw(PWD, BCrypt.gensalt(4)));
        // il primo allergene e' valido (inserito prima del fault); il secondo viola VARCHAR(255) di allergen.name
        List<Allergen> bad = List.of(new Allergen("Glutine", 0), new Allergen("x".repeat(300), 0));

        DataAccessException ex = assertThrows(DataAccessException.class,
                () -> dao.registerUserWithAllergens(u, bad));
        assertTrue(ex.getCause() instanceof SQLException, "il fault deve arrivare dal DB (SQLException)");

        assertEquals(0, u.getId(), "nessun id assegnato dopo rollback");
        assertEquals(users, count("SELECT COUNT(*) FROM `user`"));
        assertEquals(0, count("SELECT COUNT(*) FROM `user` WHERE email = ?", "fault@example.test"));
        assertEquals(balances, count("SELECT COUNT(*) FROM balance"));
        assertEquals(allergens, count("SELECT COUNT(*) FROM allergen"));
        assertEquals(0, count("SELECT COUNT(*) FROM allergen WHERE name = ?", "Glutine"));
    }

    @Test
    void registration_weakPassword_createsNothing() throws SQLException {
        long before = count("SELECT COUNT(*) FROM `user`");
        assertThrows(ValidationException.class,
                () -> auth.registerUser("tester", "weak@example.test", "short", List.of("Soia")));
        assertEquals(before, count("SELECT COUNT(*) FROM `user`"));
    }

    // ---------- 2. Login e lockout ----------

    @Test
    void login_validPassword_returnsUser() {
        User u = register("login@example.test", List.of());
        User logged = auth.login("login@example.test", PWD);
        assertEquals(u.getId(), logged.getId());
        assertEquals(0, logged.getFailedLoginAttempts());
        assertNull(logged.getLockoutUntil());
    }

    @Test
    void login_bruteForce_locksAfterThreeFailuresEvenWithCorrectPassword() {
        User u = register("brute@example.test", List.of());
        String email = "brute@example.test";

        assertThrows(AuthenticationException.class, () -> auth.login(email, WRONG_PWD));
        assertEquals(1, dao.findUserById(u.getId()).orElseThrow().getFailedLoginAttempts());
        assertThrows(AuthenticationException.class, () -> auth.login(email, WRONG_PWD));
        assertEquals(2, dao.findUserById(u.getId()).orElseThrow().getFailedLoginAttempts());
        assertNull(dao.findUserById(u.getId()).orElseThrow().getLockoutUntil());

        assertThrows(AccountLockedException.class, () -> auth.login(email, WRONG_PWD));
        User locked = dao.findUserById(u.getId()).orElseThrow();
        assertEquals(3, locked.getFailedLoginAttempts());
        assertEquals(LocalDateTime.now(CLOCK).plusMinutes(15), locked.getLockoutUntil());

        // password corretta durante il lockout: ancora bloccato
        assertThrows(AccountLockedException.class, () -> auth.login(email, PWD));
    }

    @Test
    void login_afterLockoutExpiry_succeedsAndResetsCounters() {
        User u = register("expiry@example.test", List.of());
        String email = "expiry@example.test";
        assertThrows(AuthenticationException.class, () -> auth.login(email, WRONG_PWD));
        assertThrows(AuthenticationException.class, () -> auth.login(email, WRONG_PWD));
        assertThrows(AccountLockedException.class, () -> auth.login(email, WRONG_PWD));

        Clock later = Clock.fixed(CLOCK.instant().plusSeconds(16 * 60), ZoneOffset.UTC);
        AuthProfileControl authLater = new AuthProfileControl(dao, later);
        User logged = authLater.login(email, PWD);
        assertEquals(u.getId(), logged.getId());

        User reloaded = dao.findUserById(u.getId()).orElseThrow();
        assertEquals(0, reloaded.getFailedLoginAttempts());
        assertNull(reloaded.getLockoutUntil());
    }

    @Test
    void login_successResetsPartialFailureCounter() {
        User u = register("partial@example.test", List.of());
        assertThrows(AuthenticationException.class, () -> auth.login("partial@example.test", WRONG_PWD));
        auth.login("partial@example.test", PWD);
        assertEquals(0, dao.findUserById(u.getId()).orElseThrow().getFailedLoginAttempts());
    }

    @Test
    void login_unknownEmail_isRejected() {
        assertThrows(AuthenticationException.class, () -> auth.login("nobody@example.test", PWD));
    }

    // ---------- 3. Profilo alimentare (SC_GIA_04, SC_GIA_05) ----------

    @Test
    void updateDietPreference_persistsValidStyle_andRejectsInvalid() {
        User u = register("diet@example.test", List.of());
        String valid = auth.getDietStyleCodes().get(0);
        auth.updateDietPreference(u.getId(), valid);
        assertEquals(valid, auth.getDietaryProfile(u.getId()).getDietPreference());

        assertThrows(ValidationException.class, () -> auth.updateDietPreference(u.getId(), "NOT_A_DIET"));
        assertEquals(valid, auth.getDietaryProfile(u.getId()).getDietPreference());
    }

    @Test
    void setExclusions_replacesAllergensAndPersistsTemporaryExclusions() {
        User u = register("excl@example.test", List.of("Glutine"));
        auth.setExclusions(u.getId(), List.of("Arachidi", "Uova"), "  niente funghi  ");

        assertEquals(List.of("Arachidi", "Uova"), names(dao.findAllergensByUser(u.getId())));
        assertEquals("niente funghi", auth.getDietaryProfile(u.getId()).getTemporaryExclusions());

        auth.setExclusions(u.getId(), List.of(), "   ");
        assertTrue(dao.findAllergensByUser(u.getId()).isEmpty());
        assertNull(auth.getDietaryProfile(u.getId()).getTemporaryExclusions());
    }

    @Test
    void setExclusions_doesNotTouchOtherUsers() {
        User a = register("a@example.test", List.of("Glutine"));
        User b = register("b@example.test", List.of("Soia"));
        auth.setExclusions(a.getId(), List.of("Uova"), null);
        assertEquals(List.of("Soia"), names(dao.findAllergensByUser(b.getId())));
    }

    // ---------- 4. Dispensa (SC_GDP_02, SC_GDP_03) e onboarding ----------

    @Test
    void pantry_addUpdateDelete_fullLifecycle() {
        User u = register("pantry@example.test", List.of());
        int uid = u.getId();

        PantryItem added = pantry.addPantryItem(uid, "Pasta IT", 500.0, TODAY.plusDays(10));
        assertTrue(added.getId() > 0);
        List<PantryItem> stock = pantry.getAvailableStock(uid);
        assertEquals(1, stock.size());
        assertEquals(500.0, stock.get(0).getQuantity(), 0.0001);
        assertEquals(TODAY.plusDays(10), stock.get(0).getExpirationDate());

        PantryItem change = new PantryItem(250.0, TODAY.plusDays(20), uid, added.getFoodId());
        change.setId(added.getId());
        pantry.updatePantryItem(uid, change);
        PantryItem reloaded = pantry.getAvailableStock(uid).get(0);
        assertEquals(250.0, reloaded.getQuantity(), 0.0001);
        assertEquals(TODAY.plusDays(20), reloaded.getExpirationDate());

        pantry.updateItemQuantity(uid, added.getId(), 100.0);
        assertEquals(100.0, pantry.getAvailableStock(uid).get(0).getQuantity(), 0.0001);

        pantry.deletePantryItem(uid, added.getId());
        assertTrue(dao.findPantryByUser(uid).isEmpty());
    }

    @Test
    void pantry_zeroQuantityUpdate_removesItem() {
        User u = register("zero@example.test", List.of());
        PantryItem p = pantry.addPantryItem(u.getId(), "Riso IT", 100.0, TODAY.plusDays(5));
        pantry.updateItemQuantity(u.getId(), p.getId(), 0.0);
        assertTrue(dao.findPantryByUser(u.getId()).isEmpty());
    }

    @Test
    void pantry_invalidInputs_areRejectedAndNothingPersisted() {
        User u = register("inv@example.test", List.of());
        int uid = u.getId();
        // quantita' <0, =0 ; scadenza passata (boundary: oggi e' valido, ieri no)
        assertThrows(ValidationException.class, () -> pantry.addPantryItem(uid, "Latte IT", -1.0, TODAY.plusDays(1)));
        assertThrows(ValidationException.class, () -> pantry.addPantryItem(uid, "Latte IT", 0.0, TODAY.plusDays(1)));
        assertThrows(ValidationException.class, () -> pantry.addPantryItem(uid, "Latte IT", 1.0, TODAY.minusDays(1)));
        assertTrue(dao.findPantryByUser(uid).isEmpty());

        PantryItem today = pantry.addPantryItem(uid, "Latte IT", 1.0, TODAY);
        assertEquals(TODAY, today.getExpirationDate());
        assertEquals(1, dao.findPantryByUser(uid).size());
    }

    @Test
    void pantry_isolatedPerUser_cannotModifyForeignItem() {
        User a = register("pa@example.test", List.of());
        User b = register("pb@example.test", List.of());
        PantryItem p = pantry.addPantryItem(a.getId(), "Farina IT", 100.0, TODAY.plusDays(3));
        assertThrows(ValidationException.class, () -> pantry.deletePantryItem(b.getId(), p.getId()));
        assertThrows(ValidationException.class, () -> pantry.updateItemQuantity(b.getId(), p.getId(), 5.0));
        assertEquals(1, dao.findPantryByUser(a.getId()).size());
        assertTrue(pantry.getAvailableStock(b.getId()).isEmpty());
    }

    @Test
    void completeOnboarding_setsFlagAndIsIdempotent() {
        User u = register("onb@example.test", List.of());
        assertFalse(dao.findUserById(u.getId()).orElseThrow().isOnboardingCompleted());
        auth.completeOnboarding(u.getId());
        auth.completeOnboarding(u.getId());
        assertTrue(dao.findUserById(u.getId()).orElseThrow().isOnboardingCompleted());
    }

    @Test
    void crossFlow_registerLoginProfilePantryOnboarding() {
        User u = register("flow@example.test", List.of("Glutine"));
        User logged = auth.login("flow@example.test", PWD);
        assertEquals(u.getId(), logged.getId());
        auth.updateDietPreference(logged.getId(), auth.getDietStyleCodes().get(0));
        auth.setExclusions(logged.getId(), List.of("Glutine", "Noci"), "pesce");
        pantry.addPantryItem(logged.getId(), "Mela IT", 3.0, TODAY.plusDays(4));
        auth.completeOnboarding(logged.getId());

        User profile = auth.getDietaryProfile(logged.getId());
        assertTrue(profile.isOnboardingCompleted());
        assertEquals("pesce", profile.getTemporaryExclusions());
        assertEquals(List.of("Glutine", "Noci"), names(auth.getUserAllergens(logged.getId())));
        assertEquals(1, pantry.getAvailableStock(logged.getId()).size());
    }
}
