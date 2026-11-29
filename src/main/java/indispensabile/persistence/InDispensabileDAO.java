package indispensabile.persistence;

import indispensabile.logic.exception.DataAccessException;
import indispensabile.model.Allergen;
import indispensabile.model.Food;
import indispensabile.model.PantryItem;
import indispensabile.model.User;
import indispensabile.model.enums.FoodCategory;
import indispensabile.model.enums.UnitType;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Unico punto di accesso al database. Usa solo {@link PreparedStatement} con parametri
 * posizionali e try-with-resources (ODG_02); le operazioni multi-tabella sono atomiche
 * (autoCommit=false, commit, rollback nel catch; ODG_01).
 *
 * <p>Il mapping snake_case (DB) / camelCase (Java) e' confinato nei metodi privati mapXxx.
 * Gli importi DECIMAL(10,2) sono convertiti da/verso double via BigDecimal (HALF_UP).
 * Nessun dato sensibile (password, hash, token) viene scritto nei log o nei messaggi.
 */
public class InDispensabileDAO {

    /** Funzione che opera su una Connection all'interno di una transazione. */
    @FunctionalInterface
    public interface SqlFunction<T> {
        /**
         * @param connection connessione transazionale (autoCommit=false)
         * @return risultato dell'operazione
         * @throws SQLException in caso di errore SQL (provoca il rollback)
         */
        T apply(Connection connection) throws SQLException;
    }

    private static final String SQLSTATE_UNIQUE_VIOLATION = "23505";
    private static final int MYSQL_DUPLICATE_ENTRY = 1062;

    private final DBConnection db;

    /**
     * @pre nessuna
     * @post il DAO usa la configurazione di default (config.properties o H2 locale)
     * @throws DataAccessException se l'inizializzazione del database fallisce
     */
    public InDispensabileDAO() {
        this(new DBConnection());
    }

    /**
     * @pre db != null
     * @post il DAO usa la DBConnection fornita
     * @throws IllegalArgumentException se db e' null
     */
    public InDispensabileDAO(DBConnection db) {
        if (db == null) {
            throw new IllegalArgumentException("db non puo' essere null");
        }
        this.db = db;
    }

    // ------------------------------------------------------------------ transazioni

    /**
     * Disattiva l'autoCommit.
     *
     * @pre connection != null e aperta
     * @post connection.getAutoCommit() == false
     * @throws DataAccessException se l'operazione fallisce
     */
    public void beginTransaction(Connection connection) {
        try {
            connection.setAutoCommit(false);
        } catch (SQLException e) {
            throw new DataAccessException("Impossibile avviare la transazione", e);
        }
    }

    /**
     * Esegue il commit della transazione corrente.
     *
     * @pre transazione avviata con {@link #beginTransaction(Connection)}
     * @post modifiche rese permanenti
     * @throws DataAccessException se il commit fallisce
     */
    public void commitTransaction(Connection connection) {
        try {
            connection.commit();
        } catch (SQLException e) {
            throw new DataAccessException("Commit della transazione fallito", e);
        }
    }

    /**
     * Esegue il rollback; un eventuale errore di rollback non maschera l'eccezione originale
     * (chiamare tipicamente dentro un catch).
     *
     * @pre connection != null
     * @post modifiche della transazione annullate (best effort)
     */
    public void rollbackTransaction(Connection connection) {
        try {
            connection.rollback();
        } catch (SQLException ignored) {
            // il chiamante sta gia' propagando l'errore originale
        }
    }

    /**
     * Esegue {@code work} in una transazione ACID: commit a fine, rollback su qualunque
     * eccezione, ripristino dell'autoCommit e chiusura nel finally.
     *
     * @pre work != null
     * @post esito atomico: tutte le modifiche o nessuna
     * @throws DataAccessException se work lancia SQLException (con causa) o se la connessione
     *         fallisce; le DataAccessException e le RuntimeException di work sono propagate invariate
     */
    public <T> T executeInTransaction(SqlFunction<T> work) {
        if (work == null) {
            throw new IllegalArgumentException("work non puo' essere null");
        }
        Connection conn = db.getConnection();
        try {
            beginTransaction(conn);
            T result = work.apply(conn);
            commitTransaction(conn);
            return result;
        } catch (SQLException e) {
            rollbackTransaction(conn);
            throw new DataAccessException("Errore di accesso ai dati, transazione annullata", e);
        } catch (RuntimeException e) {
            rollbackTransaction(conn);
            throw e;
        } finally {
            try {
                conn.setAutoCommit(true);
            } catch (SQLException ignored) {
                // la connessione viene comunque chiusa
            }
            try {
                conn.close();
            } catch (SQLException ignored) {
                // nulla da fare
            }
        }
    }

    // ------------------------------------------------------------------ utenti

    /**
     * Salva un utente. Design: id == 0 -> INSERT di user + balance (total_spent 0.00) nella
     * stessa transazione, con id generato impostato sull'entity; id &gt; 0 -> UPDATE dei campi
     * non-password (username, email, diet_preference, temporary_exclusions,
     * failed_login_attempts, lockout_until, onboarding_completed, reset_token,
     * reset_token_expiry). La password si cambia solo con {@link #updatePasswordHash(int, String)}.
     *
     * @pre user != null, username/email/password (hash) impostati per l'insert
     * @post insert: user.getId() &gt; 0 e balance creato; update: riga aggiornata
     * @throws IllegalArgumentException se user e' null o privo di hash in insert
     * @throws DataAccessException se email duplicata, utente inesistente (update) o errore SQL;
     *         in ogni caso rollback totale
     */
    public void saveUser(User user) {
        if (user == null) {
            throw new IllegalArgumentException("user non puo' essere null");
        }
        if (user.getId() > 0) {
            executeInTransaction(c -> {
                updateUser(c, user);
                return null;
            });
            return;
        }
        if (user.getPassword() == null) {
            throw new IllegalArgumentException("password (hash) mancante");
        }
        int id = executeInTransaction(c -> {
            int newId = insertUser(c, user);
            try (PreparedStatement ps = c.prepareStatement(
                    "INSERT INTO balance (total_spent, user_id) VALUES (?, ?)")) {
                ps.setBigDecimal(1, toDecimal(0.0));
                ps.setInt(2, newId);
                ps.executeUpdate();
            }
            return newId;
        });
        user.setId(id);
    }

    private int insertUser(Connection c, User user) throws SQLException {
        String sql = "INSERT INTO `user` (username, email, password, diet_preference, temporary_exclusions, "
                + "failed_login_attempts, lockout_until, reset_token, reset_token_expiry, onboarding_completed) "
                + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
        try (PreparedStatement ps = c.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, user.getUsername());
            ps.setString(2, user.getEmail());
            ps.setString(3, user.getPassword());
            ps.setString(4, user.getDietPreference());
            ps.setString(5, user.getTemporaryExclusions());
            ps.setInt(6, user.getFailedLoginAttempts());
            ps.setTimestamp(7, toTimestamp(user.getLockoutUntil()));
            ps.setString(8, user.getResetToken());
            ps.setTimestamp(9, toTimestamp(user.getResetTokenExpiry()));
            ps.setBoolean(10, user.isOnboardingCompleted());
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (!keys.next()) {
                    throw new SQLException("Nessun id generato per l'utente");
                }
                return keys.getInt(1);
            }
        } catch (SQLException e) {
            if (isDuplicateKey(e)) {
                throw new DataAccessException("Email gia' registrata");
            }
            throw e;
        }
    }

    private void updateUser(Connection c, User user) throws SQLException {
        String sql = "UPDATE `user` SET username = ?, email = ?, diet_preference = ?, temporary_exclusions = ?, "
                + "failed_login_attempts = ?, lockout_until = ?, reset_token = ?, reset_token_expiry = ?, "
                + "onboarding_completed = ? WHERE id = ?";
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, user.getUsername());
            ps.setString(2, user.getEmail());
            ps.setString(3, user.getDietPreference());
            ps.setString(4, user.getTemporaryExclusions());
            ps.setInt(5, user.getFailedLoginAttempts());
            ps.setTimestamp(6, toTimestamp(user.getLockoutUntil()));
            ps.setString(7, user.getResetToken());
            ps.setTimestamp(8, toTimestamp(user.getResetTokenExpiry()));
            ps.setBoolean(9, user.isOnboardingCompleted());
            ps.setInt(10, user.getId());
            if (ps.executeUpdate() == 0) {
                throw new DataAccessException("Utente inesistente: id=" + user.getId());
            }
        } catch (SQLException e) {
            if (isDuplicateKey(e)) {
                throw new DataAccessException("Email gia' registrata");
            }
            throw e;
        }
    }

    /**
     * Aggiorna l'hash della password (es. reset password).
     *
     * @pre userId &gt; 0, passwordHash non vuoto (gia' hash BCrypt)
     * @post password aggiornata
     * @throws IllegalArgumentException se passwordHash nullo/vuoto
     * @throws DataAccessException se l'utente non esiste o errore SQL
     */
    public void updatePasswordHash(int userId, String passwordHash) {
        if (passwordHash == null || passwordHash.isEmpty()) {
            throw new IllegalArgumentException("passwordHash non puo' essere vuoto");
        }
        executeInTransaction(c -> {
            try (PreparedStatement ps = c.prepareStatement("UPDATE `user` SET password = ? WHERE id = ?")) {
                ps.setString(1, passwordHash);
                ps.setInt(2, userId);
                if (ps.executeUpdate() == 0) {
                    throw new DataAccessException("Utente inesistente: id=" + userId);
                }
            }
            return null;
        });
    }

    /**
     * Cerca un utente per email.
     *
     * @pre nessuna
     * @post nessuna modifica
     * @return l'utente (con hash) oppure Optional.empty() se email nulla o non trovata
     * @throws DataAccessException se la query fallisce
     */
    public Optional<User> findUserByEmail(String email) {
        if (email == null) {
            return Optional.empty();
        }
        try (Connection c = db.getConnection();
             PreparedStatement ps = c.prepareStatement("SELECT * FROM `user` WHERE email = ?")) {
            ps.setString(1, email.trim());
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(mapUser(rs)) : Optional.empty();
            }
        } catch (SQLException e) {
            throw new DataAccessException("Errore nella ricerca utente per email", e);
        }
    }

    // ------------------------------------------------------------------ allergeni

    /**
     * @pre userId &gt; 0
     * @post nessuna modifica
     * @return allergeni dell'utente ordinati per id (lista vuota se nessuno)
     * @throws DataAccessException se la query fallisce
     */
    public List<Allergen> findAllergensByUser(int userId) {
        List<Allergen> out = new ArrayList<>();
        try (Connection c = db.getConnection();
             PreparedStatement ps = c.prepareStatement(
                     "SELECT id, name, user_id FROM allergen WHERE user_id = ? ORDER BY id")) {
            ps.setInt(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    out.add(mapAllergen(rs));
                }
            }
        } catch (SQLException e) {
            throw new DataAccessException("Errore nella lettura degli allergeni", e);
        }
        return out;
    }

    /**
     * Sostituisce atomicamente gli allergeni dell'utente (DELETE + INSERT in una transazione).
     * Gli id generati sono impostati sulle entity; user_id viene forzato a userId.
     *
     * @pre userId &gt; 0 esistente, allergens != null (elementi non null)
     * @post l'insieme degli allergeni dell'utente coincide con allergens
     * @throws IllegalArgumentException se allergens e' null o contiene null
     * @throws DataAccessException se userId non esiste o errore SQL (rollback: stato precedente intatto)
     */
    public void saveAllergens(int userId, List<Allergen> allergens) {
        if (allergens == null) {
            throw new IllegalArgumentException("allergens non valida");
        }
        for (Allergen a : allergens) {
            if (a == null) {
                throw new IllegalArgumentException("allergens non valida");
            }
        }
        executeInTransaction(c -> {
            try (PreparedStatement del = c.prepareStatement("DELETE FROM allergen WHERE user_id = ?")) {
                del.setInt(1, userId);
                del.executeUpdate();
            }
            try (PreparedStatement ins = c.prepareStatement(
                    "INSERT INTO allergen (name, user_id) VALUES (?, ?)", Statement.RETURN_GENERATED_KEYS)) {
                for (Allergen a : allergens) {
                    ins.setString(1, a.getName());
                    ins.setInt(2, userId);
                    ins.executeUpdate();
                    try (ResultSet keys = ins.getGeneratedKeys()) {
                        if (keys.next()) {
                            a.setId(keys.getInt(1));
                        }
                    }
                    a.setUserId(userId);
                }
            }
            return null;
        });
    }

    // ------------------------------------------------------------------ dispensa

    /**
     * Inserisce un elemento di dispensa e ne imposta l'id.
     *
     * @pre item != null, userId e foodId esistenti
     * @post item.getId() &gt; 0
     * @throws IllegalArgumentException se item e' null
     * @throws DataAccessException se i riferimenti non esistono o errore SQL
     */
    public void savePantryItem(PantryItem item) {
        if (item == null) {
            throw new IllegalArgumentException("item non puo' essere null");
        }
        int id = executeInTransaction(c -> {
            try (PreparedStatement ps = c.prepareStatement(
                    "INSERT INTO pantry_item (quantity, expiration_date, user_id, food_id) VALUES (?, ?, ?, ?)",
                    Statement.RETURN_GENERATED_KEYS)) {
                ps.setDouble(1, item.getQuantity());
                ps.setDate(2, Date.valueOf(item.getExpirationDate()));
                ps.setInt(3, item.getUserId());
                ps.setInt(4, item.getFoodId());
                ps.executeUpdate();
                try (ResultSet keys = ps.getGeneratedKeys()) {
                    if (!keys.next()) {
                        throw new SQLException("Nessun id generato per l'elemento di dispensa");
                    }
                    return keys.getInt(1);
                }
            }
        });
        item.setId(id);
    }

    /**
     * Aggiorna quantita', scadenza e alimento di un elemento esistente.
     *
     * @pre item != null, item.getId() &gt; 0
     * @post riga aggiornata se esiste
     * @return true se una riga e' stata aggiornata, false se l'id non esiste
     * @throws IllegalArgumentException se item e' null
     * @throws DataAccessException se errore SQL
     */
    public boolean updatePantryItem(PantryItem item) {
        if (item == null) {
            throw new IllegalArgumentException("item non puo' essere null");
        }
        return executeInTransaction(c -> {
            try (PreparedStatement ps = c.prepareStatement(
                    "UPDATE pantry_item SET quantity = ?, expiration_date = ?, food_id = ? WHERE id = ?")) {
                ps.setDouble(1, item.getQuantity());
                ps.setDate(2, Date.valueOf(item.getExpirationDate()));
                ps.setInt(3, item.getFoodId());
                ps.setInt(4, item.getId());
                return ps.executeUpdate() > 0;
            }
        });
    }

    /**
     * @pre nessuna
     * @post l'elemento non esiste piu'
     * @return true se eliminato, false se non esisteva
     * @throws DataAccessException se errore SQL
     */
    public boolean deletePantryItem(int id) {
        return executeInTransaction(c -> {
            try (PreparedStatement ps = c.prepareStatement("DELETE FROM pantry_item WHERE id = ?")) {
                ps.setInt(1, id);
                return ps.executeUpdate() > 0;
            }
        });
    }

    /**
     * @pre userId &gt; 0
     * @post nessuna modifica
     * @return elementi di dispensa con {@link Food} associato (JOIN), ordinati per scadenza e id
     * @throws DataAccessException se la query fallisce
     */
    public List<PantryItem> findPantryByUser(int userId) {
        return queryPantry(PANTRY_SELECT + " WHERE p.user_id = ? ORDER BY p.expiration_date, p.id", userId, null);
    }

    /**
     * Elementi con expiration_date &lt;= referenceDate + 1 giorno (incluso gli gia' scaduti),
     * coerente con {@link PantryItem#isExpiringWithin24Hours()}.
     *
     * @pre referenceDate != null
     * @post nessuna modifica
     * @return elementi in scadenza con Food associato, ordinati per scadenza e id
     * @throws IllegalArgumentException se referenceDate e' null
     * @throws DataAccessException se la query fallisce
     */
    public List<PantryItem> findExpiringItems(int userId, LocalDate referenceDate) {
        if (referenceDate == null) {
            throw new IllegalArgumentException("referenceDate non puo' essere null");
        }
        return queryPantry(PANTRY_SELECT + " WHERE p.user_id = ? AND p.expiration_date <= ? "
                + "ORDER BY p.expiration_date, p.id", userId, referenceDate.plusDays(1));
    }

    private static final String PANTRY_SELECT =
            "SELECT p.id, p.quantity, p.expiration_date, p.user_id, p.food_id, "
                    + "f.name AS food_name, f.category AS food_category, f.unit_type AS food_unit_type, "
                    + "f.kcal_per_unit AS food_kcal FROM pantry_item p JOIN food f ON f.id = p.food_id";

    private List<PantryItem> queryPantry(String sql, int userId, LocalDate maxExpiration) {
        List<PantryItem> out = new ArrayList<>();
        try (Connection c = db.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, userId);
            if (maxExpiration != null) {
                ps.setDate(2, Date.valueOf(maxExpiration));
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    out.add(mapPantryItem(rs));
                }
            }
        } catch (SQLException e) {
            throw new DataAccessException("Errore nella lettura della dispensa", e);
        }
        return out;
    }

    // ------------------------------------------------------------------ mapping

    private User mapUser(ResultSet rs) throws SQLException {
        User u = new User();
        u.setId(rs.getInt("id"));
        u.setUsername(rs.getString("username"));
        u.setEmail(rs.getString("email"));
        u.setPasswordHash(rs.getString("password"));
        u.setDietPreference(rs.getString("diet_preference"));
        u.setTemporaryExclusions(rs.getString("temporary_exclusions"));
        u.setFailedLoginAttempts(rs.getInt("failed_login_attempts"));
        u.setLockoutUntil(fromTimestamp(rs.getTimestamp("lockout_until")));
        u.setResetToken(rs.getString("reset_token"));
        u.setResetTokenExpiry(fromTimestamp(rs.getTimestamp("reset_token_expiry")));
        u.setOnboardingCompleted(rs.getBoolean("onboarding_completed"));
        return u;
    }

    private Allergen mapAllergen(ResultSet rs) throws SQLException {
        Allergen a = new Allergen();
        a.setId(rs.getInt("id"));
        a.setName(rs.getString("name"));
        a.setUserId(rs.getInt("user_id"));
        return a;
    }

    private PantryItem mapPantryItem(ResultSet rs) throws SQLException {
        Food f = new Food();
        f.setId(rs.getInt("food_id"));
        f.setName(rs.getString("food_name"));
        f.setCategory(FoodCategory.valueOf(rs.getString("food_category")));
        f.setUnitType(UnitType.valueOf(rs.getString("food_unit_type")));
        f.setKcalPerUnit(rs.getDouble("food_kcal"));
        PantryItem p = new PantryItem();
        p.setId(rs.getInt("id"));
        p.setQuantity(rs.getDouble("quantity"));
        Date d = rs.getDate("expiration_date");
        p.setExpirationDate(d.toLocalDate());
        p.setUserId(rs.getInt("user_id"));
        p.setFood(f); // imposta anche foodId
        return p;
    }

    // ------------------------------------------------------------------ helper

    private static BigDecimal toDecimal(double value) {
        return BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP);
    }

    /** Conversione DECIMAL(10,2) -> double (usata dai metodi economici dell'Onda 1). */
    @SuppressWarnings("unused")
    private static double fromDecimal(BigDecimal value) {
        return value == null ? 0.0 : value.setScale(2, RoundingMode.HALF_UP).doubleValue();
    }

    private static Timestamp toTimestamp(LocalDateTime value) {
        return value == null ? null : Timestamp.valueOf(value);
    }

    private static LocalDateTime fromTimestamp(Timestamp value) {
        return value == null ? null : value.toLocalDateTime();
    }

    private static boolean isDuplicateKey(SQLException e) {
        String state = e.getSQLState();
        return e.getErrorCode() == MYSQL_DUPLICATE_ENTRY || SQLSTATE_UNIQUE_VIOLATION.equals(state);
    }
}
