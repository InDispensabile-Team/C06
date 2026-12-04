package indispensabile.persistence;

import static indispensabile.persistence.H2TestSupport.allergen;
import static indispensabile.persistence.H2TestSupport.count;
import static indispensabile.persistence.H2TestSupport.freshDb;
import static indispensabile.persistence.H2TestSupport.newUser;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import indispensabile.logic.exception.DataAccessException;
import indispensabile.model.Allergen;
import indispensabile.model.PantryItem;
import indispensabile.model.User;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Smoke test DAO su H2 in-memory (Onda 0): transazioni ACID, utenti, allergeni, dispensa.
 *
 * <p>Category Partition:
 * <ul>
 *   <li>executeInTransaction: lavoro ok (commit) | SQLException a meta' (rollback + DataAccessException)
 *       | RuntimeException a meta' (rollback + stessa eccezione) | work null (IllegalArgumentException)</li>
 *   <li>saveUser: email nuova | email duplicata | password hash mancante</li>
 *   <li>findUserByEmail: esistente | inesistente | null | payload SQL injection (testo letterale)</li>
 *   <li>saveAllergens: lista valida | lista vuota (svuota) | fallimento a meta' (rollback, stato precedente)
 *       | payload injection come nome</li>
 *   <li>findExpiringItems (ref 2030-06-10, soglia ref+1 inclusa): ieri, oggi, domani = in scadenza;
 *       dopodomani = no (boundary)</li>
 * </ul>
 */
class InDispensabileDaoIntegrationTest {

    private static final LocalDate REF = LocalDate.of(2030, 6, 10);

    private DBConnection db;
    private InDispensabileDAO dao;

    @BeforeEach
    void setUp() {
        db = freshDb();
        dao = new InDispensabileDAO(db);
    }

    // ---------------------------------------------------------------- transazioni

    @Test
    void executeInTransactionRollsBackOnSqlExceptionMidway() {
        DataAccessException ex = assertThrows(DataAccessException.class, () -> dao.executeInTransaction(c -> {
            try (PreparedStatement ps = c.prepareStatement(
                    "INSERT INTO `user` (username, email, password) VALUES ('a','a@x.it','h')")) {
                ps.executeUpdate();
            }
            try (PreparedStatement ps = c.prepareStatement(
                    "INSERT INTO `user` (username, email, password) VALUES ('b','a@x.it','h')")) {
                ps.executeUpdate(); // email duplicata -> SQLException
            }
            return null;
        }));
        assertTrue(ex.getCause() instanceof SQLException);
        assertEquals(0L, count(db, "SELECT COUNT(*) FROM `user`"));
    }

    @Test
    void executeInTransactionRollsBackOnRuntimeException() {
        IllegalStateException boom = new IllegalStateException("boom");
        IllegalStateException ex = assertThrows(IllegalStateException.class, () -> dao.executeInTransaction(c -> {
            try (PreparedStatement ps = c.prepareStatement(
                    "INSERT INTO `user` (username, email, password) VALUES ('a','a@x.it','h')")) {
                ps.executeUpdate();
            }
            throw boom;
        }));
        assertEquals(boom, ex);
        assertEquals(0L, count(db, "SELECT COUNT(*) FROM `user`"));
    }

    @Test
    void executeInTransactionCommitsOnSuccess() {
        int result = dao.executeInTransaction(c -> {
            try (PreparedStatement ps = c.prepareStatement(
                    "INSERT INTO `user` (username, email, password) VALUES ('a','a@x.it','h')")) {
                return ps.executeUpdate();
            }
        });
        assertEquals(1, result);
        assertEquals(1L, count(db, "SELECT COUNT(*) FROM `user`"));
    }

    @Test
    void executeInTransactionNullWorkRejected() {
        assertThrows(IllegalArgumentException.class, () -> dao.executeInTransaction(null));
    }

    @Test
    void constructorRejectsNullDb() {
        assertThrows(IllegalArgumentException.class, () -> new InDispensabileDAO(null));
    }

    // ---------------------------------------------------------------- utenti

    @Test
    void saveUserCreatesUserAndZeroBalanceAtomically() {
        User u = newUser(dao, "mario@example.it");
        assertTrue(u.getId() > 0);
        assertEquals(1L, count(db, "SELECT COUNT(*) FROM `user`"));
        assertEquals(1L, count(db, "SELECT COUNT(*) FROM balance WHERE user_id = " + u.getId()
                + " AND total_spent = 0.00"));
    }

    @Test
    void saveUserDuplicateEmailThrowsAndLeavesNoOrphanBalance() {
        newUser(dao, "dup@example.it");
        User second = new User("altro", "dup@example.it", "P4ssw0rd45!");
        assertThrows(DataAccessException.class, () -> dao.saveUser(second));
        assertEquals(0, second.getId());
        assertEquals(1L, count(db, "SELECT COUNT(*) FROM `user`"));
        assertEquals(1L, count(db, "SELECT COUNT(*) FROM balance"));
        assertEquals(0L, count(db, "SELECT COUNT(*) FROM balance WHERE user_id NOT IN (SELECT id FROM `user`)"));
    }

    @Test
    void saveUserFailureAfterUserInsertLeavesNoUserRow() throws SQLException {
        // Simula un errore nel secondo statement (balance) rendendolo impossibile via vincolo.
        H2TestSupport.exec(db, "ALTER TABLE balance ADD CONSTRAINT chk_never CHECK (total_spent < 0)");
        User u = new User("mario", "rollback@example.it", "P4ssw0rd45!");
        assertThrows(DataAccessException.class, () -> dao.saveUser(u));
        assertEquals(0L, count(db, "SELECT COUNT(*) FROM `user`"), "rollback ACID: nessun utente residuo");
        assertEquals(0L, count(db, "SELECT COUNT(*) FROM balance"));
    }

    @Test
    void saveUserWithoutPasswordHashRejected() {
        User u = new User();
        u.setUsername("x");
        u.setEmail("x@x.it");
        assertThrows(IllegalArgumentException.class, () -> dao.saveUser(u));
        assertThrows(IllegalArgumentException.class, () -> dao.saveUser(null));
    }

    @Test
    void saveUserUpdateExistingAndUnknownId() {
        User u = newUser(dao, "upd@example.it");
        u.setFailedLoginAttempts(2);
        u.setOnboardingCompleted(true);
        dao.saveUser(u);
        User loaded = dao.findUserByEmail("upd@example.it").orElseThrow();
        assertEquals(2, loaded.getFailedLoginAttempts());
        assertTrue(loaded.isOnboardingCompleted());
        User ghost = new User("g", "g@x.it", "P4ssw0rd45!");
        ghost.setId(9999);
        assertThrows(DataAccessException.class, () -> dao.saveUser(ghost));
    }

    @Test
    void findUserByEmailRoundTripWithVerifiableBcryptHash() {
        User u = newUser(dao, "round@example.it");
        User loaded = dao.findUserByEmail("  round@example.it ").orElseThrow();
        assertEquals(u.getId(), loaded.getId());
        assertEquals("mario", loaded.getUsername());
        assertEquals("OMNIVORE", loaded.getDietPreference());
        assertTrue(loaded.getPassword().startsWith("$2"));
        assertNotEquals("P4ssw0rd45!", loaded.getPassword());
        assertTrue(loaded.verifyPassword("P4ssw0rd45!"));
        assertFalse(loaded.verifyPassword("wrong"));
    }

    @Test
    void findUserByEmailUnknownOrNullIsEmpty() {
        assertEquals(Optional.empty(), dao.findUserByEmail("nobody@example.it"));
        assertEquals(Optional.empty(), dao.findUserByEmail(null));
    }

    @Test
    void findUserByIdFoundAndNotFound() {
        User u = newUser(dao, "byid@example.it");
        User loaded = dao.findUserById(u.getId()).orElseThrow();
        assertEquals("byid@example.it", loaded.getEmail());
        assertEquals(u.getId(), loaded.getId());
        assertEquals(Optional.empty(), dao.findUserById(987654));
    }

    @Test
    void findUserByIdMapsDietPreferenceAndTemporaryExclusions() throws SQLException {
        User u = newUser(dao, "diet@example.it");
        try (java.sql.Connection c = db.getConnection();
             PreparedStatement ps = c.prepareStatement(
                     "UPDATE `user` SET diet_preference = ?, temporary_exclusions = ? WHERE id = ?")) {
            ps.setString(1, "VEGAN");
            ps.setString(2, "noci, lattosio");
            ps.setInt(3, u.getId());
            ps.executeUpdate();
        }
        User loaded = dao.findUserById(u.getId()).orElseThrow();
        assertEquals("VEGAN", loaded.getDietPreference());
        assertEquals("noci, lattosio", loaded.getTemporaryExclusions());
    }

    @Test
    void updatePasswordHashWorksAndUnknownUserFails() {
        User u = newUser(dao, "pw@example.it");
        User other = new User("o", "o@x.it", "N3wP4ss!word");
        dao.updatePasswordHash(u.getId(), other.getPassword());
        assertTrue(dao.findUserByEmail("pw@example.it").orElseThrow().verifyPassword("N3wP4ss!word"));
        assertThrows(DataAccessException.class, () -> dao.updatePasswordHash(9999, "hash"));
        assertThrows(IllegalArgumentException.class, () -> dao.updatePasswordHash(u.getId(), ""));
    }

    // ---------------------------------------------------------------- SQL injection

    @ParameterizedTest
    @ValueSource(strings = {"' OR '1'='1", "x'; DROP TABLE pantry_item; --", "a@b.it' OR 1=1 --"})
    void sqlInjectionPayloadInEmailIsLiteralText(String payload) {
        newUser(dao, "victim@example.it");
        assertEquals(Optional.empty(), dao.findUserByEmail(payload));
        assertEquals(0L, count(db, "SELECT COUNT(*) FROM pantry_item"), "tabella pantry_item ancora presente");
    }

    @ParameterizedTest
    @ValueSource(strings = {"' OR '1'='1", "x'; DROP TABLE pantry_item; --"})
    void sqlInjectionPayloadAsAllergenNameStoredLiterally(String payload) {
        User u = newUser(dao, "alg@example.it");
        dao.saveAllergens(u.getId(), List.of(allergen(payload)));
        List<Allergen> found = dao.findAllergensByUser(u.getId());
        assertEquals(1, found.size());
        assertEquals(payload.trim(), found.get(0).getName());
        assertEquals(0L, count(db, "SELECT COUNT(*) FROM pantry_item"));
        assertEquals(1L, count(db, "SELECT COUNT(*) FROM `user`"));
    }

    // ---------------------------------------------------------------- allergeni

    @Test
    void saveAllergensReplacesSetAndAssignsIds() {
        User u = newUser(dao, "a1@example.it");
        Allergen g = allergen("glutine");
        dao.saveAllergens(u.getId(), List.of(g, allergen("lattosio")));
        assertTrue(g.getId() > 0);
        assertEquals(u.getId(), g.getUserId());
        assertEquals(2, dao.findAllergensByUser(u.getId()).size());
        dao.saveAllergens(u.getId(), List.of(allergen("arachidi")));
        List<Allergen> now = dao.findAllergensByUser(u.getId());
        assertEquals(1, now.size());
        assertEquals("arachidi", now.get(0).getName());
        dao.saveAllergens(u.getId(), List.of());
        assertTrue(dao.findAllergensByUser(u.getId()).isEmpty());
    }

    @Test
    void saveAllergensIsAtomicOnFailureKeepsPreviousState() {
        User u = newUser(dao, "a2@example.it");
        dao.saveAllergens(u.getId(), List.of(allergen("glutine")));
        // il secondo elemento viola la FK (user inesistente non applicabile: forziamo nome > 255 caratteri)
        Allergen tooLong = allergen("x".repeat(300));
        assertThrows(DataAccessException.class,
                () -> dao.saveAllergens(u.getId(), List.of(allergen("nuovo"), tooLong)));
        List<Allergen> now = dao.findAllergensByUser(u.getId());
        assertEquals(1, now.size(), "rollback: restano gli allergeni precedenti");
        assertEquals("glutine", now.get(0).getName());
    }

    @Test
    void saveAllergensRejectsNullInputs() {
        assertThrows(IllegalArgumentException.class, () -> dao.saveAllergens(1, null));
        java.util.ArrayList<Allergen> withNull = new java.util.ArrayList<>();
        withNull.add(null);
        assertThrows(IllegalArgumentException.class, () -> dao.saveAllergens(1, withNull));
    }

    // ---------------------------------------------------------------- dispensa

    private PantryItem pantry(User u, double qty, LocalDate exp) {
        PantryItem p = new PantryItem(qty, exp, u.getId(), 1);
        dao.savePantryItem(p);
        return p;
    }

    @Test
    void pantrySaveUpdateDeleteAndFind() {
        User u = newUser(dao, "p@example.it");
        PantryItem p = pantry(u, 250.0, REF.plusDays(10));
        assertTrue(p.getId() > 0);
        List<PantryItem> list = dao.findPantryByUser(u.getId());
        assertEquals(1, list.size());
        assertEquals(250.0, list.get(0).getQuantity());
        assertEquals(REF.plusDays(10), list.get(0).getExpirationDate());
        assertTrue(list.get(0).getFood() != null && list.get(0).getFood().getName() != null);

        p.decreaseQuantity(50);
        assertTrue(dao.updatePantryItem(p));
        assertEquals(200.0, dao.findPantryByUser(u.getId()).get(0).getQuantity());

        assertTrue(dao.deletePantryItem(p.getId()));
        assertFalse(dao.deletePantryItem(p.getId()));
        assertTrue(dao.findPantryByUser(u.getId()).isEmpty());
        PantryItem ghost = new PantryItem(1, REF, u.getId(), 1);
        ghost.setId(9999);
        assertFalse(dao.updatePantryItem(ghost));
    }

    @Test
    void pantryIsolatedPerUser() {
        User a = newUser(dao, "pa@example.it");
        User b = newUser(dao, "pb@example.it");
        pantry(a, 1, REF);
        assertEquals(1, dao.findPantryByUser(a.getId()).size());
        assertTrue(dao.findPantryByUser(b.getId()).isEmpty());
    }

    @Test
    void findExpiringItemsUsesFixedReferenceDateBoundary() {
        User u = newUser(dao, "exp@example.it");
        pantry(u, 1, REF.minusDays(1));
        pantry(u, 1, REF);
        pantry(u, 1, REF.plusDays(1));
        pantry(u, 1, REF.plusDays(2));
        List<PantryItem> expiring = dao.findExpiringItems(u.getId(), REF);
        assertEquals(3, expiring.size());
        assertEquals(REF.plusDays(1), expiring.get(2).getExpirationDate());
        assertThrows(IllegalArgumentException.class, () -> dao.findExpiringItems(u.getId(), null));
    }

    @Test
    void savePantryItemWithUnknownFoodRollsBackWithDataAccessException() {
        User u = newUser(dao, "fk@example.it");
        PantryItem p = new PantryItem(1, REF, u.getId(), 99999);
        assertThrows(DataAccessException.class, () -> dao.savePantryItem(p));
        assertEquals(0L, count(db, "SELECT COUNT(*) FROM pantry_item"));
        assertThrows(IllegalArgumentException.class, () -> dao.savePantryItem(null));
    }

    // ---------------------------------------------------------------- profilo / reset password

    @Test
    void findUserByResetTokenFoundAndMapped() {
        User u = newUser(dao, "rt@example.it");
        u.setResetToken("tok-test-1");
        u.setResetTokenExpiry(java.time.LocalDateTime.of(2030, 1, 1, 10, 0));
        dao.saveUser(u);
        User f = dao.findUserByResetToken("tok-test-1").orElseThrow();
        assertEquals(u.getId(), f.getId());
        assertEquals("tok-test-1", f.getResetToken());
        assertEquals(java.time.LocalDateTime.of(2030, 1, 1, 10, 0), f.getResetTokenExpiry());
    }

    @Test
    void findUserByResetTokenAbsentOrNull() {
        newUser(dao, "rt2@example.it");
        assertTrue(dao.findUserByResetToken("nope").isEmpty());
        assertTrue(dao.findUserByResetToken(null).isEmpty());
        assertTrue(dao.findUserByResetToken("").isEmpty());
    }

    @Test
    void updateDietAndExclusionsUpdatesBoth() {
        User u = newUser(dao, "d1@example.it");
        dao.updateDietAndExclusions(u.getId(), "VEGAN", "cipolla");
        User f = dao.findUserById(u.getId()).orElseThrow();
        assertEquals("VEGAN", f.getDietPreference());
        assertEquals("cipolla", f.getTemporaryExclusions());
        assertThrows(DataAccessException.class, () -> dao.updateDietAndExclusions(99999, "VEGAN", null));
        assertThrows(IllegalArgumentException.class, () -> dao.updateDietAndExclusions(u.getId(), " ", null));
    }

    @Test
    void updateDietPreferenceKeepsExclusions() {
        User u = newUser(dao, "d2@example.it");
        dao.updateDietAndExclusions(u.getId(), "VEGAN", "aglio");
        dao.updateDietPreference(u.getId(), "MEDITERRANEAN");
        User f = dao.findUserById(u.getId()).orElseThrow();
        assertEquals("MEDITERRANEAN", f.getDietPreference());
        assertEquals("aglio", f.getTemporaryExclusions());
        assertThrows(DataAccessException.class, () -> dao.updateDietPreference(99999, "VEGAN"));
        assertThrows(IllegalArgumentException.class, () -> dao.updateDietPreference(u.getId(), null));
    }

    @Test
    void replaceAllergensAndExclusionsCommitsBoth() {
        User u = newUser(dao, "ra1@example.it");
        dao.saveAllergens(u.getId(), List.of(allergen("glutine")));
        dao.replaceAllergensAndExclusions(u.getId(), List.of(allergen("lattosio"), allergen("uova")), "sedano");
        assertEquals("sedano", dao.findUserById(u.getId()).orElseThrow().getTemporaryExclusions());
        List<Allergen> now = dao.findAllergensByUser(u.getId());
        assertEquals(2, now.size());
        assertEquals("lattosio", now.get(0).getName());
        assertThrows(IllegalArgumentException.class, () -> dao.replaceAllergensAndExclusions(u.getId(), null, "x"));
        assertThrows(DataAccessException.class,
                () -> dao.replaceAllergensAndExclusions(99999, List.of(), "x"));
    }

    @Test
    void replaceAllergensAndExclusionsRollsBackOnInvalidAllergen() {
        User u = newUser(dao, "ra2@example.it");
        dao.updateDietAndExclusions(u.getId(), "OMNIVORE", "vecchia");
        dao.saveAllergens(u.getId(), List.of(allergen("glutine")));
        Allergen tooLong = allergen("x".repeat(300));
        assertThrows(DataAccessException.class,
                () -> dao.replaceAllergensAndExclusions(u.getId(), List.of(allergen("nuovo"), tooLong), "nuova"));
        assertEquals("vecchia", dao.findUserById(u.getId()).orElseThrow().getTemporaryExclusions());
        List<Allergen> now = dao.findAllergensByUser(u.getId());
        assertEquals(1, now.size());
        assertEquals("glutine", now.get(0).getName());
    }

    @Test
    void resetPasswordAndClearTokenUpdatesHashAndNullsToken() {
        User u = newUser(dao, "rp@example.it");
        u.setResetToken("tok-test-2");
        u.setResetTokenExpiry(java.time.LocalDateTime.of(2030, 1, 1, 10, 0));
        dao.saveUser(u);
        dao.resetPasswordAndClearToken(u.getId(), "hash-test-new");
        User f = dao.findUserById(u.getId()).orElseThrow();
        assertEquals("hash-test-new", f.getPassword());
        assertEquals(null, f.getResetToken());
        assertEquals(null, f.getResetTokenExpiry());
        assertTrue(dao.findUserByResetToken("tok-test-2").isEmpty());
        assertThrows(DataAccessException.class, () -> dao.resetPasswordAndClearToken(99999, "h"));
        assertThrows(IllegalArgumentException.class, () -> dao.resetPasswordAndClearToken(u.getId(), ""));
    }

    @Test
    void setOnboardingCompletedIsIdempotent() {
        User u = newUser(dao, "ob@example.it");
        assertFalse(dao.findUserById(u.getId()).orElseThrow().isOnboardingCompleted());
        dao.setOnboardingCompleted(u.getId());
        dao.setOnboardingCompleted(u.getId());
        assertTrue(dao.findUserById(u.getId()).orElseThrow().isOnboardingCompleted());
        assertThrows(DataAccessException.class, () -> dao.setOnboardingCompleted(99999));
    }
}
