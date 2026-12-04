package indispensabile.persistence;

import indispensabile.logic.exception.DataAccessException;
import indispensabile.model.Allergen;
import indispensabile.model.Balance;
import indispensabile.model.ExpenseRecord;
import indispensabile.model.Food;
import indispensabile.model.Meal;
import indispensabile.model.PantryItem;
import indispensabile.model.RecipeIngredient;
import indispensabile.model.ShoppingList;
import indispensabile.model.ShoppingListItem;
import indispensabile.model.User;
import indispensabile.model.WeeklyMenu;
import indispensabile.model.enums.DayOfWeek;
import indispensabile.model.enums.FoodCategory;
import indispensabile.model.enums.MealType;
import indispensabile.model.enums.ShoppingListStatus;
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
import java.sql.Types;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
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

    /**
     * Registra un nuovo utente in un'unica transazione ACID: user + balance (0.00) + allergeni
     * (SC_GPR_01, ODG_01). Se l'inserimento di un allergene fallisce, nessuna riga viene persistita.
     *
     * @pre user != null con id == 0 e password (hash) impostata; allergens != null (elementi non null,
     *      eventualmente vuota)
     * @post user.getId() &gt; 0, balance a 0.00 e allergeni salvati (con id e userId impostati)
     * @throws IllegalArgumentException se user/allergens sono null, user ha gia' un id, hash mancante
     *         o allergens contiene null
     * @throws DataAccessException se email duplicata o errore SQL; rollback totale
     */
    public void registerUserWithAllergens(User user, List<Allergen> allergens) {
        if (user == null || user.getId() > 0) {
            throw new IllegalArgumentException("user non valido per la registrazione");
        }
        if (user.getPassword() == null) {
            throw new IllegalArgumentException("password (hash) mancante");
        }
        if (allergens == null) {
            throw new IllegalArgumentException("allergens non valida");
        }
        for (Allergen a : allergens) {
            if (a == null) {
                throw new IllegalArgumentException("allergens non valida");
            }
        }
        int id = executeInTransaction(c -> {
            int newId = insertUser(c, user);
            try (PreparedStatement ps = c.prepareStatement(
                    "INSERT INTO balance (total_spent, user_id) VALUES (?, ?)")) {
                ps.setBigDecimal(1, toDecimal(0.0));
                ps.setInt(2, newId);
                ps.executeUpdate();
            }
            replaceAllergens(c, newId, allergens);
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
     * Cerca un utente per token di reset password (la scadenza e' verificata dal Controller).
     *
     * @pre nessuna
     * @post nessuna modifica
     * @return l'utente oppure Optional.empty() se token nullo/vuoto o non trovato
     * @throws DataAccessException se la query fallisce
     */
    public Optional<User> findUserByResetToken(String token) {
        if (token == null || token.isEmpty()) {
            return Optional.empty();
        }
        try (Connection c = db.getConnection();
             PreparedStatement ps = c.prepareStatement("SELECT * FROM `user` WHERE reset_token = ?")) {
            ps.setString(1, token);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(mapUser(rs)) : Optional.empty();
            }
        } catch (SQLException e) {
            throw new DataAccessException("Errore nella ricerca utente per token di reset", e);
        }
    }

    /**
     * Aggiorna dieta ed esclusioni temporanee dell'utente.
     *
     * @pre userId &gt; 0 esistente, dietPreference non vuota
     * @post diet_preference e temporary_exclusions aggiornati
     * @throws IllegalArgumentException se dietPreference nulla/vuota
     * @throws DataAccessException se l'utente non esiste o errore SQL
     */
    public void updateDietAndExclusions(int userId, String dietPreference, String temporaryExclusions) {
        requireDiet(dietPreference);
        try (Connection c = db.getConnection();
             PreparedStatement ps = c.prepareStatement(
                     "UPDATE `user` SET diet_preference = ?, temporary_exclusions = ? WHERE id = ?")) {
            ps.setString(1, dietPreference.trim());
            ps.setString(2, temporaryExclusions);
            ps.setInt(3, userId);
            if (ps.executeUpdate() == 0) {
                throw new DataAccessException("Utente inesistente: id=" + userId);
            }
        } catch (SQLException e) {
            throw new DataAccessException("Errore nell'aggiornamento di dieta ed esclusioni", e);
        }
    }

    /**
     * Aggiorna solo la preferenza dietetica dell'utente.
     *
     * @pre userId &gt; 0 esistente, dietPreference non vuota
     * @post diet_preference aggiornato
     * @throws IllegalArgumentException se dietPreference nulla/vuota
     * @throws DataAccessException se l'utente non esiste o errore SQL
     */
    public void updateDietPreference(int userId, String dietPreference) {
        requireDiet(dietPreference);
        try (Connection c = db.getConnection();
             PreparedStatement ps = c.prepareStatement("UPDATE `user` SET diet_preference = ? WHERE id = ?")) {
            ps.setString(1, dietPreference.trim());
            ps.setInt(2, userId);
            if (ps.executeUpdate() == 0) {
                throw new DataAccessException("Utente inesistente: id=" + userId);
            }
        } catch (SQLException e) {
            throw new DataAccessException("Errore nell'aggiornamento della dieta", e);
        }
    }

    private static void requireDiet(String dietPreference) {
        if (dietPreference == null || dietPreference.isBlank()) {
            throw new IllegalArgumentException("dietPreference non puo' essere vuota");
        }
    }

    /**
     * Imposta il nuovo hash e invalida il token di reset in un solo statement.
     *
     * @pre userId &gt; 0 esistente, passwordHash non vuoto (hash BCrypt)
     * @post password aggiornata, reset_token e reset_token_expiry NULL
     * @throws IllegalArgumentException se passwordHash nullo/vuoto
     * @throws DataAccessException se l'utente non esiste o errore SQL
     */
    public void resetPasswordAndClearToken(int userId, String passwordHash) {
        if (passwordHash == null || passwordHash.isEmpty()) {
            throw new IllegalArgumentException("passwordHash non puo' essere vuoto");
        }
        try (Connection c = db.getConnection();
             PreparedStatement ps = c.prepareStatement(
                     "UPDATE `user` SET password = ?, reset_token = NULL, reset_token_expiry = NULL WHERE id = ?")) {
            ps.setString(1, passwordHash);
            ps.setInt(2, userId);
            if (ps.executeUpdate() == 0) {
                throw new DataAccessException("Utente inesistente: id=" + userId);
            }
        } catch (SQLException e) {
            throw new DataAccessException("Errore nel reset della password", e);
        }
    }

    /**
     * Segna completato l'onboarding (idempotente).
     *
     * @pre userId &gt; 0 esistente
     * @post onboarding_completed = TRUE
     * @throws DataAccessException se l'utente non esiste o errore SQL
     */
    public void setOnboardingCompleted(int userId) {
        try (Connection c = db.getConnection();
             PreparedStatement ps = c.prepareStatement(
                     "UPDATE `user` SET onboarding_completed = TRUE WHERE id = ?")) {
            ps.setInt(1, userId);
            if (ps.executeUpdate() == 0) {
                throw new DataAccessException("Utente inesistente: id=" + userId);
            }
        } catch (SQLException e) {
            throw new DataAccessException("Errore nell'aggiornamento dell'onboarding", e);
        }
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

    /**
     * Cerca un utente per id.
     *
     * @pre nessuna
     * @post nessuna modifica
     * @return l'utente (con hash) oppure Optional.empty() se non trovato
     * @throws DataAccessException se la query fallisce
     */
    public Optional<User> findUserById(int id) {
        try (Connection c = db.getConnection();
             PreparedStatement ps = c.prepareStatement("SELECT * FROM `user` WHERE id = ?")) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(mapUser(rs)) : Optional.empty();
            }
        } catch (SQLException e) {
            throw new DataAccessException("Errore nella ricerca utente per id", e);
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
            replaceAllergens(c, userId, allergens);
            return null;
        });
    }

    private void replaceAllergens(Connection c, int userId, List<Allergen> allergens) throws SQLException {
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
    }

    /**
     * Aggiorna in un'unica transazione le esclusioni temporanee e sostituisce gli allergeni.
     *
     * @pre userId &gt; 0 esistente, allergens != null (elementi non null)
     * @post temporary_exclusions e allergeni dell'utente coincidono con i valori forniti
     * @throws IllegalArgumentException se allergens e' null o contiene null
     * @throws DataAccessException se l'utente non esiste o errore SQL (rollback: stato precedente intatto)
     */
    public void replaceAllergensAndExclusions(int userId, List<Allergen> allergens, String temporaryExclusions) {
        if (allergens == null) {
            throw new IllegalArgumentException("allergens non valida");
        }
        for (Allergen a : allergens) {
            if (a == null) {
                throw new IllegalArgumentException("allergens non valida");
            }
        }
        executeInTransaction(c -> {
            try (PreparedStatement ps = c.prepareStatement(
                    "UPDATE `user` SET temporary_exclusions = ? WHERE id = ?")) {
                ps.setString(1, temporaryExclusions);
                ps.setInt(2, userId);
                if (ps.executeUpdate() == 0) {
                    throw new DataAccessException("Utente inesistente: id=" + userId);
                }
            }
            replaceAllergens(c, userId, allergens);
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
        return executeInTransaction(c -> updatePantryItem(c, item));
    }

    /**
     * Variante partecipante a una transazione esterna di {@link #updatePantryItem(PantryItem)}.
     * NON esegue commit/rollback e non chiude la connessione.
     *
     * @pre c aperta con autoCommit=false; item != null, item.getId() &gt; 0
     * @post riga aggiornata (non committata) se esiste
     * @return true se una riga e' stata aggiornata
     * @throws IllegalArgumentException se c o item sono null
     * @throws SQLException in caso di errore SQL (il chiamante effettua il rollback)
     */
    public boolean updatePantryItem(Connection c, PantryItem item) throws SQLException {
        if (c == null || item == null) {
            throw new IllegalArgumentException("connection e item non possono essere null");
        }
        try (PreparedStatement ps = c.prepareStatement(
                "UPDATE pantry_item SET quantity = ?, expiration_date = ?, food_id = ? WHERE id = ?")) {
            ps.setDouble(1, item.getQuantity());
            ps.setDate(2, Date.valueOf(item.getExpirationDate()));
            ps.setInt(3, item.getFoodId());
            ps.setInt(4, item.getId());
            return ps.executeUpdate() > 0;
        }
    }

    /**
     * Come {@link #updatePantryItem(Connection, PantryItem)} ma filtra anche per user_id
     * (ODG_02): aggiorna solo se l'elemento appartiene a {@code userId}.
     *
     * @pre c aperta con autoCommit=false; item != null, item.getId() &gt; 0
     * @post riga aggiornata (non committata) se esiste ed e' dell'utente
     * @return true se aggiornata, false se inesistente o di altro utente
     * @throws IllegalArgumentException se c o item sono null
     * @throws SQLException in caso di errore SQL (il chiamante effettua il rollback)
     */
    public boolean updatePantryItem(Connection c, int userId, PantryItem item) throws SQLException {
        if (c == null || item == null) {
            throw new IllegalArgumentException("connection e item non possono essere null");
        }
        try (PreparedStatement ps = c.prepareStatement(
                "UPDATE pantry_item SET quantity = ?, expiration_date = ?, food_id = ? "
                        + "WHERE id = ? AND user_id = ?")) {
            ps.setDouble(1, item.getQuantity());
            ps.setDate(2, Date.valueOf(item.getExpirationDate()));
            ps.setInt(3, item.getFoodId());
            ps.setInt(4, item.getId());
            ps.setInt(5, userId);
            return ps.executeUpdate() > 0;
        }
    }

    /**
     * @pre nessuna
     * @post l'elemento non esiste piu'
     * @return true se eliminato, false se non esisteva
     * @throws DataAccessException se errore SQL
     */
    public boolean deletePantryItem(int id) {
        return executeInTransaction(c -> deletePantryItem(c, id));
    }

    /**
     * Variante partecipante a una transazione esterna di {@link #deletePantryItem(int)}.
     * NON esegue commit/rollback e non chiude la connessione.
     *
     * @pre c aperta con autoCommit=false
     * @post elemento eliminato (non committato)
     * @return true se eliminato, false se non esisteva
     * @throws IllegalArgumentException se c e' null
     * @throws SQLException in caso di errore SQL (il chiamante effettua il rollback)
     */
    public boolean deletePantryItem(Connection c, int id) throws SQLException {
        if (c == null) {
            throw new IllegalArgumentException("connection non puo' essere null");
        }
        try (PreparedStatement ps = c.prepareStatement("DELETE FROM pantry_item WHERE id = ?")) {
            ps.setInt(1, id);
            return ps.executeUpdate() > 0;
        }
    }

    /**
     * Come {@link #deletePantryItem(Connection, int)} ma filtra anche per user_id (ODG_02).
     *
     * @pre c aperta con autoCommit=false
     * @post elemento eliminato (non committato) se esiste ed e' dell'utente
     * @return true se eliminato, false se inesistente o di altro utente
     * @throws IllegalArgumentException se c e' null
     * @throws SQLException in caso di errore SQL (il chiamante effettua il rollback)
     */
    public boolean deletePantryItem(Connection c, int userId, int id) throws SQLException {
        if (c == null) {
            throw new IllegalArgumentException("connection non puo' essere null");
        }
        try (PreparedStatement ps = c.prepareStatement(
                "DELETE FROM pantry_item WHERE id = ? AND user_id = ?")) {
            ps.setInt(1, id);
            ps.setInt(2, userId);
            return ps.executeUpdate() > 0;
        }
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

    // ------------------------------------------------------------------ alimenti

    /**
     * @pre nessuna
     * @post nessuna modifica
     * @return l'alimento con l'id dato, o Optional.empty() se inesistente
     * @throws DataAccessException se la query fallisce
     */
    public Optional<Food> findFoodById(int id) {
        try (Connection c = db.getConnection();
             PreparedStatement ps = c.prepareStatement(FOOD_SELECT + " WHERE id = ?")) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(mapFood(rs)) : Optional.empty();
            }
        } catch (SQLException e) {
            throw new DataAccessException("Errore nella ricerca dell'alimento", e);
        }
    }

    /**
     * @pre nessuna
     * @post nessuna modifica
     * @return l'alimento con il nome dato (dopo trim), o Optional.empty() se nullo/inesistente
     * @throws DataAccessException se la query fallisce
     */
    public Optional<Food> findFoodByName(String name) {
        if (name == null) {
            return Optional.empty();
        }
        try (Connection c = db.getConnection();
             PreparedStatement ps = c.prepareStatement(FOOD_SELECT + " WHERE name = ?")) {
            ps.setString(1, name.trim());
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(mapFood(rs)) : Optional.empty();
            }
        } catch (SQLException e) {
            throw new DataAccessException("Errore nella ricerca dell'alimento per nome", e);
        }
    }

    /**
     * Salva un alimento: id == 0 -&gt; INSERT con id generato impostato; id &gt; 0 -&gt; UPDATE.
     *
     * @pre food != null con name, category, unitType validi
     * @post insert: food.getId() &gt; 0; update: riga aggiornata
     * @throws IllegalArgumentException se food e' null
     * @throws DataAccessException se il nome e' duplicato, l'alimento (update) non esiste o errore SQL
     */
    public void saveFood(Food food) {
        if (food == null) {
            throw new IllegalArgumentException("food non puo' essere null");
        }
        if (food.getId() > 0) {
            executeInTransaction(c -> {
                try (PreparedStatement ps = c.prepareStatement(
                        "UPDATE food SET name = ?, category = ?, unit_type = ?, kcal_per_unit = ? WHERE id = ?")) {
                    ps.setString(1, food.getName());
                    ps.setString(2, food.getCategory().name());
                    ps.setString(3, food.getUnitType().name());
                    ps.setDouble(4, food.getKcalPerUnit());
                    ps.setInt(5, food.getId());
                    if (ps.executeUpdate() == 0) {
                        throw new DataAccessException("Alimento inesistente: id=" + food.getId());
                    }
                } catch (SQLException e) {
                    if (isDuplicateKey(e)) {
                        throw new DataAccessException("Alimento gia' presente: " + food.getName());
                    }
                    throw e;
                }
                return null;
            });
            return;
        }
        int id = executeInTransaction(c -> {
            try (PreparedStatement ps = c.prepareStatement(
                    "INSERT INTO food (name, category, unit_type, kcal_per_unit) VALUES (?, ?, ?, ?)",
                    Statement.RETURN_GENERATED_KEYS)) {
                ps.setString(1, food.getName());
                ps.setString(2, food.getCategory().name());
                ps.setString(3, food.getUnitType().name());
                ps.setDouble(4, food.getKcalPerUnit());
                ps.executeUpdate();
                try (ResultSet keys = ps.getGeneratedKeys()) {
                    if (!keys.next()) {
                        throw new SQLException("Nessun id generato per l'alimento");
                    }
                    return keys.getInt(1);
                }
            } catch (SQLException e) {
                if (isDuplicateKey(e)) {
                    throw new DataAccessException("Alimento gia' presente: " + food.getName());
                }
                throw e;
            }
        });
        food.setId(id);
    }

    // ------------------------------------------------------------------ piano settimanale

    /**
     * Salva atomicamente weekly_menu + 14 meal + recipe_ingredient di ogni meal +
     * weekly_menu_pantry (UC_GIA_01). Gli id generati sono impostati sulle entity.
     *
     * @pre menu != null con userId esistente, esattamente 14 meal, ingredienti con foodId esistenti;
     *      pantryItemIds (nullable = nessuno) appartenenti all'utente del menu
     * @post menu, meal e ingredienti hanno id &gt; 0; weekly_menu_pantry popolata
     * @throws IllegalArgumentException se menu e' null o non contiene esattamente 14 meal
     * @throws DataAccessException se un riferimento non esiste/non e' dell'utente o errore SQL
     *         (rollback totale)
     */
    public void saveWeeklyMenu(WeeklyMenu menu, List<Integer> pantryItemIds) {
        if (menu == null) {
            throw new IllegalArgumentException("menu non puo' essere null");
        }
        if (menu.getMeals() == null || menu.getMeals().size() != 14) {
            throw new IllegalArgumentException("Il menu settimanale deve contenere esattamente 14 pasti");
        }
        for (Meal m : menu.getMeals()) {
            if (m == null) {
                throw new IllegalArgumentException("Il menu contiene un pasto null");
            }
        }
        List<Integer> pantryIds = pantryItemIds == null ? new ArrayList<>() : pantryItemIds;
        executeInTransaction(c -> {
            try (PreparedStatement ps = c.prepareStatement(
                    "INSERT INTO weekly_menu (start_date, end_date, diet_preference, user_id) VALUES (?, ?, ?, ?)",
                    Statement.RETURN_GENERATED_KEYS)) {
                ps.setDate(1, Date.valueOf(menu.getStartDate()));
                ps.setDate(2, Date.valueOf(menu.getEndDate()));
                ps.setString(3, menu.getDietPreference());
                ps.setInt(4, menu.getUserId());
                ps.executeUpdate();
                menu.setId(generatedKey(ps, "il menu settimanale"));
            }
            for (Meal meal : menu.getMeals()) {
                meal.setWeeklyMenuId(menu.getId());
                try (PreparedStatement ps = c.prepareStatement(
                        "INSERT INTO meal (name, recipe_procedure, total_kcal, `day`, `time`, is_consumed, "
                                + "weekly_menu_id) VALUES (?, ?, ?, ?, ?, ?, ?)",
                        Statement.RETURN_GENERATED_KEYS)) {
                    ps.setString(1, meal.getName());
                    ps.setString(2, meal.getRecipeProcedure());
                    ps.setDouble(3, meal.getTotalKcal());
                    ps.setString(4, meal.getDay().name());
                    ps.setString(5, meal.getTime().name());
                    ps.setBoolean(6, meal.isConsumed());
                    ps.setInt(7, menu.getId());
                    ps.executeUpdate();
                    meal.setId(generatedKey(ps, "il pasto"));
                }
                for (RecipeIngredient ing : meal.getIngredients()) {
                    ing.setMealId(meal.getId());
                    try (PreparedStatement ps = c.prepareStatement(
                            "INSERT INTO recipe_ingredient (required_quantity, meal_id, food_id) VALUES (?, ?, ?)",
                            Statement.RETURN_GENERATED_KEYS)) {
                        ps.setDouble(1, ing.getRequiredQuantity());
                        ps.setInt(2, meal.getId());
                        ps.setInt(3, ing.getFoodId());
                        ps.executeUpdate();
                        ing.setId(generatedKey(ps, "l'ingrediente"));
                    }
                }
            }
            for (Integer pantryId : pantryIds) {
                if (pantryId == null) {
                    throw new IllegalArgumentException("pantryItemIds contiene null");
                }
                try (PreparedStatement ps = c.prepareStatement(
                        "INSERT INTO weekly_menu_pantry (weekly_menu_id, pantry_item_id) "
                                + "SELECT ?, id FROM pantry_item WHERE id = ? AND user_id = ?")) {
                    ps.setInt(1, menu.getId());
                    ps.setInt(2, pantryId);
                    ps.setInt(3, menu.getUserId());
                    if (ps.executeUpdate() == 0) {
                        throw new DataAccessException("Elemento di dispensa non valido: id=" + pantryId);
                    }
                }
            }
            return null;
        });
    }

    /**
     * Menu attivo: start_date &lt;= referenceDate &lt;= end_date, il piu' recente (id piu' alto),
     * con Meal e RecipeIngredient (con Food) caricati.
     *
     * @pre referenceDate != null
     * @post nessuna modifica
     * @return il menu attivo dell'utente o Optional.empty()
     * @throws IllegalArgumentException se referenceDate e' null
     * @throws DataAccessException se la query fallisce
     */
    public Optional<WeeklyMenu> findActiveWeeklyMenuByUser(int userId, LocalDate referenceDate) {
        if (referenceDate == null) {
            throw new IllegalArgumentException("referenceDate non puo' essere null");
        }
        try (Connection c = db.getConnection();
             PreparedStatement ps = c.prepareStatement(
                     "SELECT id, start_date, end_date, diet_preference, user_id FROM weekly_menu "
                             + "WHERE user_id = ? AND start_date <= ? AND end_date >= ? "
                             + "ORDER BY start_date DESC, id DESC LIMIT 1")) {
            ps.setInt(1, userId);
            ps.setDate(2, Date.valueOf(referenceDate));
            ps.setDate(3, Date.valueOf(referenceDate));
            WeeklyMenu menu;
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    return Optional.empty();
                }
                menu = mapWeeklyMenu(rs);
            }
            List<Meal> meals = new ArrayList<>();
            try (PreparedStatement mps = c.prepareStatement(
                    MEAL_SELECT + " WHERE m.weekly_menu_id = ? ORDER BY m.id")) {
                mps.setInt(1, menu.getId());
                try (ResultSet rs = mps.executeQuery()) {
                    while (rs.next()) {
                        meals.add(mapMeal(rs));
                    }
                }
            }
            Map<Integer, Meal> byId = new HashMap<>();
            for (Meal m : meals) {
                byId.put(m.getId(), m);
            }
            try (PreparedStatement ips = c.prepareStatement(INGREDIENT_SELECT
                    + " JOIN meal m ON m.id = r.meal_id WHERE m.weekly_menu_id = ? ORDER BY r.id")) {
                ips.setInt(1, menu.getId());
                try (ResultSet rs = ips.executeQuery()) {
                    while (rs.next()) {
                        RecipeIngredient ing = mapRecipeIngredient(rs);
                        Meal owner = byId.get(ing.getMealId());
                        if (owner != null) {
                            owner.addIngredient(ing);
                        }
                    }
                }
            }
            menu.setMeals(meals);
            return Optional.of(menu);
        } catch (SQLException e) {
            throw new DataAccessException("Errore nella lettura del menu settimanale", e);
        }
    }

    /**
     * Pasto (con ingredienti e Food) solo se appartiene a un menu dell'utente.
     *
     * @pre nessuna
     * @post nessuna modifica
     * @return il pasto o Optional.empty() se inesistente o di altro utente
     * @throws DataAccessException se la query fallisce
     */
    public Optional<Meal> findMealById(int mealId, int userId) {
        try (Connection c = db.getConnection();
             PreparedStatement ps = c.prepareStatement(MEAL_SELECT
                     + " JOIN weekly_menu w ON w.id = m.weekly_menu_id WHERE m.id = ? AND w.user_id = ?")) {
            ps.setInt(1, mealId);
            ps.setInt(2, userId);
            Meal meal;
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    return Optional.empty();
                }
                meal = mapMeal(rs);
            }
            try (PreparedStatement ips = c.prepareStatement(
                    INGREDIENT_SELECT + " WHERE r.meal_id = ? ORDER BY r.id")) {
                ips.setInt(1, mealId);
                try (ResultSet rs = ips.executeQuery()) {
                    while (rs.next()) {
                        meal.addIngredient(mapRecipeIngredient(rs));
                    }
                }
            }
            return Optional.of(meal);
        } catch (SQLException e) {
            throw new DataAccessException("Errore nella lettura del pasto", e);
        }
    }

    /**
     * Imposta is_consumed = true sul pasto, solo se appartiene a un menu dell'utente.
     *
     * @pre nessuna
     * @post pasto marcato consumato se esiste ed e' dell'utente
     * @return true se aggiornato, false se inesistente o non dell'utente
     * @throws DataAccessException se errore SQL
     */
    public boolean markMealConsumed(int mealId, int userId) {
        return executeInTransaction(c -> markMealConsumed(c, mealId, userId));
    }

    /**
     * Variante partecipante a una transazione esterna di {@link #markMealConsumed(int, int)}.
     * NON esegue commit/rollback e non chiude la connessione.
     *
     * @pre c aperta con autoCommit=false
     * @post pasto marcato consumato (non committato) se esiste ed e' dell'utente
     * @return true se aggiornato, false se inesistente o non dell'utente
     * @throws IllegalArgumentException se c e' null
     * @throws SQLException in caso di errore SQL (il chiamante effettua il rollback)
     */
    public boolean markMealConsumed(Connection c, int mealId, int userId) throws SQLException {
        if (c == null) {
            throw new IllegalArgumentException("connection non puo' essere null");
        }
        try (PreparedStatement ps = c.prepareStatement(
                "UPDATE meal SET is_consumed = TRUE WHERE id = ? AND weekly_menu_id IN "
                        + "(SELECT id FROM weekly_menu WHERE user_id = ?)")) {
            ps.setInt(1, mealId);
            ps.setInt(2, userId);
            return ps.executeUpdate() > 0;
        }
    }

    // ------------------------------------------------------------------ lista della spesa

    /**
     * Lista ACTIVE o DRAFT piu' recente (creation_date, id decrescenti). L'entity ShoppingList non
     * contiene gli item: caricarli con {@link #findShoppingListItems(int, int)}.
     *
     * @pre nessuna
     * @post nessuna modifica
     * @return la lista attiva dell'utente o Optional.empty()
     * @throws DataAccessException se la query fallisce
     */
    public Optional<ShoppingList> findActiveShoppingListByUser(int userId) {
        try (Connection c = db.getConnection();
             PreparedStatement ps = c.prepareStatement(
                     "SELECT id, creation_date, total_spent, status, user_id FROM shopping_list "
                             + "WHERE user_id = ? AND status IN ('ACTIVE', 'DRAFT') "
                             + "ORDER BY creation_date DESC, id DESC LIMIT 1")) {
            ps.setInt(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(mapShoppingList(rs)) : Optional.empty();
            }
        } catch (SQLException e) {
            throw new DataAccessException("Errore nella lettura della lista della spesa", e);
        }
    }

    /**
     * Item di una lista dell'utente, ordinati per id.
     *
     * @pre nessuna
     * @post nessuna modifica
     * @return item della lista (vuota se lista inesistente o di altro utente)
     * @throws DataAccessException se la query fallisce
     */
    public List<ShoppingListItem> findShoppingListItems(int userId, int shoppingListId) {
        List<ShoppingListItem> out = new ArrayList<>();
        try (Connection c = db.getConnection();
             PreparedStatement ps = c.prepareStatement(
                     "SELECT i.id, i.quantity_to_buy, i.is_bought, i.shopping_list_id, i.food_id "
                             + "FROM shopping_list_item i JOIN shopping_list l ON l.id = i.shopping_list_id "
                             + "WHERE l.id = ? AND l.user_id = ? ORDER BY i.id")) {
            ps.setInt(1, shoppingListId);
            ps.setInt(2, userId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    out.add(mapShoppingListItem(rs));
                }
            }
        } catch (SQLException e) {
            throw new DataAccessException("Errore nella lettura degli item della lista", e);
        }
        return out;
    }

    /**
     * Salva una lista: id == 0 -&gt; INSERT con id generato; id &gt; 0 -&gt; UPDATE
     * (creation_date, total_spent, status) filtrato per user_id.
     *
     * @pre list != null con userId valido
     * @post insert: list.getId() &gt; 0; update: riga aggiornata
     * @throws IllegalArgumentException se list e' null o senza creationDate
     * @throws DataAccessException se la lista (update) non esiste per l'utente o errore SQL
     */
    public void saveShoppingList(ShoppingList list) {
        if (list == null) {
            throw new IllegalArgumentException("list non puo' essere null");
        }
        if (list.getCreationDate() == null) {
            throw new IllegalArgumentException("creationDate mancante");
        }
        if (list.getId() > 0) {
            executeInTransaction(c -> {
                try (PreparedStatement ps = c.prepareStatement(
                        "UPDATE shopping_list SET creation_date = ?, total_spent = ?, status = ? "
                                + "WHERE id = ? AND user_id = ?")) {
                    ps.setDate(1, Date.valueOf(list.getCreationDate()));
                    ps.setBigDecimal(2, toDecimal(list.getTotalSpent()));
                    ps.setString(3, list.getStatus().name());
                    ps.setInt(4, list.getId());
                    ps.setInt(5, list.getUserId());
                    if (ps.executeUpdate() == 0) {
                        throw new DataAccessException("Lista della spesa inesistente: id=" + list.getId());
                    }
                }
                return null;
            });
            return;
        }
        int id = executeInTransaction(c -> {
            try (PreparedStatement ps = c.prepareStatement(
                    "INSERT INTO shopping_list (creation_date, total_spent, status, user_id) VALUES (?, ?, ?, ?)",
                    Statement.RETURN_GENERATED_KEYS)) {
                ps.setDate(1, Date.valueOf(list.getCreationDate()));
                ps.setBigDecimal(2, toDecimal(list.getTotalSpent()));
                ps.setString(3, list.getStatus().name());
                ps.setInt(4, list.getUserId());
                ps.executeUpdate();
                return generatedKey(ps, "la lista della spesa");
            }
        });
        list.setId(id);
    }

    /**
     * Aggiunge un item alla lista dell'utente; se esiste gia' un item non acquistato con lo stesso
     * food ne somma la quantita' (item.getId() punta all'item risultante).
     *
     * @pre item != null con foodId esistente e quantityToBuy &gt; 0; la lista appartiene a userId
     * @post item.getId() &gt; 0 e item.getShoppingListId() == shoppingListId
     * @throws IllegalArgumentException se item e' null
     * @throws DataAccessException se la lista non e' dell'utente o errore SQL
     */
    public void addShoppingListItem(int userId, int shoppingListId, ShoppingListItem item) {
        if (item == null) {
            throw new IllegalArgumentException("item non puo' essere null");
        }
        executeInTransaction(c -> {
            addShoppingListItem(c, userId, shoppingListId, item);
            return null;
        });
    }

    /**
     * Variante partecipante a una transazione esterna di
     * {@link #addShoppingListItem(int, int, ShoppingListItem)}. NON esegue commit/rollback e non
     * chiude la connessione: lo fa il chiamante (es. {@link #executeInTransaction(SqlFunction)}).
     *
     * @pre c aperta con autoCommit=false; item != null con foodId esistente e quantityToBuy &gt; 0;
     *      la lista appartiene a userId
     * @post item.getId() &gt; 0 e item.getShoppingListId() == shoppingListId (modifiche non ancora
     *       committate)
     * @throws IllegalArgumentException se c o item sono null
     * @throws DataAccessException se la lista non e' dell'utente
     * @throws SQLException in caso di errore SQL (il chiamante effettua il rollback)
     */
    public void addShoppingListItem(Connection c, int userId, int shoppingListId, ShoppingListItem item)
            throws SQLException {
        if (c == null || item == null) {
            throw new IllegalArgumentException("connection e item non possono essere null");
        }
        requireOwnedList(c, userId, shoppingListId);
        int id = -1;
        try (PreparedStatement ps = c.prepareStatement(
                "SELECT id FROM shopping_list_item WHERE shopping_list_id = ? AND food_id = ? "
                        + "AND is_bought = FALSE ORDER BY id LIMIT 1")) {
            ps.setInt(1, shoppingListId);
            ps.setInt(2, item.getFoodId());
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    id = rs.getInt(1);
                }
            }
        }
        if (id >= 0) {
            try (PreparedStatement up = c.prepareStatement(
                    "UPDATE shopping_list_item SET quantity_to_buy = quantity_to_buy + ? WHERE id = ?")) {
                up.setDouble(1, item.getQuantityToBuy());
                up.setInt(2, id);
                up.executeUpdate();
            }
        } else {
            try (PreparedStatement ps = c.prepareStatement(
                    "INSERT INTO shopping_list_item (quantity_to_buy, is_bought, shopping_list_id, food_id) "
                            + "VALUES (?, ?, ?, ?)", Statement.RETURN_GENERATED_KEYS)) {
                ps.setDouble(1, item.getQuantityToBuy());
                ps.setBoolean(2, item.isBought());
                ps.setInt(3, shoppingListId);
                ps.setInt(4, item.getFoodId());
                ps.executeUpdate();
                id = generatedKey(ps, "l'item della lista");
            }
        }
        item.setId(id);
        item.setShoppingListId(shoppingListId);
    }

    /**
     * Rimuove un item solo se appartiene a una lista dell'utente.
     *
     * @pre nessuna
     * @post item eliminato se esisteva ed era dell'utente
     * @return true se eliminato, false altrimenti
     * @throws DataAccessException se errore SQL
     */
    public boolean removeShoppingListItem(int userId, int itemId) {
        return executeInTransaction(c -> {
            try (PreparedStatement ps = c.prepareStatement(
                    "DELETE FROM shopping_list_item WHERE id = ? AND shopping_list_id IN "
                            + "(SELECT id FROM shopping_list WHERE user_id = ?)")) {
                ps.setInt(1, itemId);
                ps.setInt(2, userId);
                return ps.executeUpdate() > 0;
            }
        });
    }

    /**
     * Checkout atomico (UC_GLS_06): lista -&gt; COMPLETED + total_spent, carico in dispensa
     * (somma la quantita' se stesso food e stessa scadenza), expense_record collegato alla lista,
     * balance.total_spent += totalSpent.
     *
     * @pre totalSpent &gt;= 0, date != null, la lista appartiene a userId e non e' COMPLETED
     * @post tutte le modifiche applicate; in caso di errore nessuna
     * @throws IllegalArgumentException se totalSpent &lt; 0 o date null
     * @throws DataAccessException se la lista non e' dell'utente, e' gia' COMPLETED o errore SQL
     *         (rollback totale)
     */
    public void completeShoppingListCheckout(int userId, int shoppingListId, double totalSpent,
                                             List<PantryItem> itemsToStock, LocalDate date) {
        if (totalSpent < 0) {
            throw new IllegalArgumentException("totalSpent deve essere >= 0");
        }
        if (date == null) {
            throw new IllegalArgumentException("date non puo' essere null");
        }
        List<PantryItem> stock = itemsToStock == null ? new ArrayList<>() : itemsToStock;
        executeInTransaction(c -> {
            String status = requireOwnedList(c, userId, shoppingListId);
            if (ShoppingListStatus.COMPLETED.name().equals(status)) {
                throw new DataAccessException("Lista della spesa gia' completata: id=" + shoppingListId);
            }
            try (PreparedStatement ps = c.prepareStatement(
                    "UPDATE shopping_list SET status = 'COMPLETED', total_spent = ? WHERE id = ? AND user_id = ?")) {
                ps.setBigDecimal(1, toDecimal(totalSpent));
                ps.setInt(2, shoppingListId);
                ps.setInt(3, userId);
                ps.executeUpdate();
            }
            for (PantryItem p : stock) {
                if (p == null) {
                    throw new IllegalArgumentException("itemsToStock contiene null");
                }
                stockPantryItem(c, userId, p);
            }
            insertExpense(c, userId, date, totalSpent, shoppingListId);
            addToBalance(c, userId, totalSpent);
            return null;
        });
    }

    private String requireOwnedList(Connection c, int userId, int shoppingListId) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(
                "SELECT status FROM shopping_list WHERE id = ? AND user_id = ?")) {
            ps.setInt(1, shoppingListId);
            ps.setInt(2, userId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    throw new DataAccessException("Lista della spesa inesistente: id=" + shoppingListId);
                }
                return rs.getString(1);
            }
        }
    }

    private void stockPantryItem(Connection c, int userId, PantryItem p) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(
                "SELECT id FROM pantry_item WHERE user_id = ? AND food_id = ? AND expiration_date = ? "
                        + "ORDER BY id LIMIT 1")) {
            ps.setInt(1, userId);
            ps.setInt(2, p.getFoodId());
            ps.setDate(3, Date.valueOf(p.getExpirationDate()));
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    int existingId = rs.getInt(1);
                    try (PreparedStatement up = c.prepareStatement(
                            "UPDATE pantry_item SET quantity = quantity + ? WHERE id = ? AND user_id = ?")) {
                        up.setDouble(1, p.getQuantity());
                        up.setInt(2, existingId);
                        up.setInt(3, userId);
                        up.executeUpdate();
                    }
                    p.setId(existingId);
                    return;
                }
            }
        }
        try (PreparedStatement ps = c.prepareStatement(
                "INSERT INTO pantry_item (quantity, expiration_date, user_id, food_id) VALUES (?, ?, ?, ?)",
                Statement.RETURN_GENERATED_KEYS)) {
            ps.setDouble(1, p.getQuantity());
            ps.setDate(2, Date.valueOf(p.getExpirationDate()));
            ps.setInt(3, userId);
            ps.setInt(4, p.getFoodId());
            ps.executeUpdate();
            p.setId(generatedKey(ps, "l'elemento di dispensa"));
            p.setUserId(userId);
        }
    }

    // ------------------------------------------------------------------ economia

    /**
     * Registra una spesa (anche manuale, RF_GEC_02) e aggiorna balance.total_spent atomicamente.
     * Il balance_id e' risolto dall'utente; shoppingListId nullable.
     *
     * @pre record != null con date/amount validi; se shoppingListId != null la lista e' dell'utente
     * @post record.getId() &gt; 0, record.getBalanceId() valorizzato, balance.total_spent += amount
     * @throws IllegalArgumentException se record e' null o senza data
     * @throws DataAccessException se l'utente/lista non esistono, lista gia' collegata o errore SQL
     *         (rollback totale)
     */
    public void saveExpenseRecord(int userId, ExpenseRecord record) {
        if (record == null) {
            throw new IllegalArgumentException("record non puo' essere null");
        }
        if (record.getDate() == null) {
            throw new IllegalArgumentException("date mancante");
        }
        int[] ids = executeInTransaction(c -> {
            if (record.getShoppingListId() != null) {
                requireOwnedList(c, userId, record.getShoppingListId());
            }
            int[] result = insertExpense(c, userId, record.getDate(), record.getAmount(), record.getShoppingListId());
            addToBalance(c, userId, record.getAmount());
            return result;
        });
        record.setId(ids[0]);
        record.setBalanceId(ids[1]);
    }

    private int[] insertExpense(Connection c, int userId, LocalDate date, double amount, Integer shoppingListId)
            throws SQLException {
        int balanceId = resolveBalanceId(c, userId);
        try (PreparedStatement ps = c.prepareStatement(
                "INSERT INTO expense_record (`date`, amount, balance_id, shopping_list_id) VALUES (?, ?, ?, ?)",
                Statement.RETURN_GENERATED_KEYS)) {
            ps.setDate(1, Date.valueOf(date));
            ps.setBigDecimal(2, toDecimal(amount));
            ps.setInt(3, balanceId);
            if (shoppingListId == null) {
                ps.setNull(4, Types.INTEGER);
            } else {
                ps.setInt(4, shoppingListId);
            }
            ps.executeUpdate();
            return new int[] {generatedKey(ps, "la spesa"), balanceId};
        } catch (SQLException e) {
            if (isDuplicateKey(e)) {
                throw new DataAccessException("Spesa gia' registrata per questa lista");
            }
            throw e;
        }
    }

    private int resolveBalanceId(Connection c, int userId) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("SELECT id FROM balance WHERE user_id = ?")) {
            ps.setInt(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    throw new DataAccessException("Bilancio inesistente per l'utente: id=" + userId);
                }
                return rs.getInt(1);
            }
        }
    }

    private void addToBalance(Connection c, int userId, double amount) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(
                "UPDATE balance SET total_spent = total_spent + ? WHERE user_id = ?")) {
            ps.setBigDecimal(1, toDecimal(amount));
            ps.setInt(2, userId);
            if (ps.executeUpdate() == 0) {
                throw new DataAccessException("Bilancio inesistente per l'utente: id=" + userId);
            }
        }
    }

    /**
     * @pre nessuna
     * @post nessuna modifica
     * @return spese dell'utente ordinate per data e id decrescenti
     * @throws DataAccessException se la query fallisce
     */
    public List<ExpenseRecord> findExpensesByUser(int userId) {
        List<ExpenseRecord> out = new ArrayList<>();
        try (Connection c = db.getConnection();
             PreparedStatement ps = c.prepareStatement(
                     "SELECT e.id, e.`date`, e.amount, e.balance_id, e.shopping_list_id "
                             + "FROM expense_record e JOIN balance b ON b.id = e.balance_id "
                             + "WHERE b.user_id = ? ORDER BY e.`date` DESC, e.id DESC")) {
            ps.setInt(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    out.add(mapExpenseRecord(rs));
                }
            }
        } catch (SQLException e) {
            throw new DataAccessException("Errore nella lettura delle spese", e);
        }
        return out;
    }

    /**
     * @pre nessuna
     * @post nessuna modifica
     * @return il bilancio dell'utente o Optional.empty()
     * @throws DataAccessException se la query fallisce
     */
    public Optional<Balance> findBalanceByUser(int userId) {
        try (Connection c = db.getConnection();
             PreparedStatement ps = c.prepareStatement(
                     "SELECT id, total_spent, user_id FROM balance WHERE user_id = ?")) {
            ps.setInt(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(mapBalance(rs)) : Optional.empty();
            }
        } catch (SQLException e) {
            throw new DataAccessException("Errore nella lettura del bilancio", e);
        }
    }

    private static int generatedKey(PreparedStatement ps, String what) throws SQLException {
        try (ResultSet keys = ps.getGeneratedKeys()) {
            if (!keys.next()) {
                throw new SQLException("Nessun id generato per " + what);
            }
            return keys.getInt(1);
        }
    }

    private static final String FOOD_SELECT = "SELECT id, name, category, unit_type, kcal_per_unit FROM food";

    private static final String MEAL_SELECT =
            "SELECT m.id, m.name, m.recipe_procedure, m.total_kcal, m.`day` AS meal_day, m.`time` AS meal_time, "
                    + "m.is_consumed, m.weekly_menu_id FROM meal m";

    private static final String INGREDIENT_SELECT =
            "SELECT r.id, r.required_quantity, r.meal_id, r.food_id, "
                    + "f.name AS food_name, f.category AS food_category, f.unit_type AS food_unit_type, "
                    + "f.kcal_per_unit AS food_kcal FROM recipe_ingredient r JOIN food f ON f.id = r.food_id";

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

    private Food mapFood(ResultSet rs) throws SQLException {
        Food f = new Food();
        f.setId(rs.getInt("id"));
        f.setName(rs.getString("name"));
        f.setCategory(FoodCategory.valueOf(rs.getString("category")));
        f.setUnitType(UnitType.valueOf(rs.getString("unit_type")));
        f.setKcalPerUnit(rs.getDouble("kcal_per_unit"));
        return f;
    }

    private WeeklyMenu mapWeeklyMenu(ResultSet rs) throws SQLException {
        WeeklyMenu w = new WeeklyMenu();
        w.setId(rs.getInt("id"));
        w.setPeriod(rs.getDate("start_date").toLocalDate(), rs.getDate("end_date").toLocalDate());
        w.setDietPreference(rs.getString("diet_preference"));
        w.setUserId(rs.getInt("user_id"));
        return w;
    }

    private Meal mapMeal(ResultSet rs) throws SQLException {
        Meal m = new Meal();
        m.setId(rs.getInt("id"));
        m.setName(rs.getString("name"));
        m.setRecipeProcedure(rs.getString("recipe_procedure"));
        m.setTotalKcal(rs.getDouble("total_kcal"));
        m.setDay(DayOfWeek.valueOf(rs.getString("meal_day")));
        m.setTime(MealType.valueOf(rs.getString("meal_time")));
        m.setConsumed(rs.getBoolean("is_consumed"));
        m.setWeeklyMenuId(rs.getInt("weekly_menu_id"));
        return m;
    }

    private RecipeIngredient mapRecipeIngredient(ResultSet rs) throws SQLException {
        Food f = new Food();
        f.setId(rs.getInt("food_id"));
        f.setName(rs.getString("food_name"));
        f.setCategory(FoodCategory.valueOf(rs.getString("food_category")));
        f.setUnitType(UnitType.valueOf(rs.getString("food_unit_type")));
        f.setKcalPerUnit(rs.getDouble("food_kcal"));
        RecipeIngredient r = new RecipeIngredient();
        r.setId(rs.getInt("id"));
        r.setRequiredQuantity(rs.getDouble("required_quantity"));
        r.setMealId(rs.getInt("meal_id"));
        r.setFood(f); // imposta anche foodId
        return r;
    }

    private ShoppingList mapShoppingList(ResultSet rs) throws SQLException {
        ShoppingList l = new ShoppingList();
        l.setId(rs.getInt("id"));
        l.setCreationDate(rs.getDate("creation_date").toLocalDate());
        l.setTotalSpent(fromDecimal(rs.getBigDecimal("total_spent")));
        l.setStatus(ShoppingListStatus.valueOf(rs.getString("status")));
        l.setUserId(rs.getInt("user_id"));
        return l;
    }

    private ShoppingListItem mapShoppingListItem(ResultSet rs) throws SQLException {
        ShoppingListItem i = new ShoppingListItem();
        i.setId(rs.getInt("id"));
        i.setQuantityToBuy(rs.getDouble("quantity_to_buy"));
        i.setBought(rs.getBoolean("is_bought"));
        i.setShoppingListId(rs.getInt("shopping_list_id"));
        i.setFoodId(rs.getInt("food_id"));
        return i;
    }

    private ExpenseRecord mapExpenseRecord(ResultSet rs) throws SQLException {
        ExpenseRecord e = new ExpenseRecord();
        e.setId(rs.getInt("id"));
        e.setDate(rs.getDate("date").toLocalDate());
        e.setAmount(fromDecimal(rs.getBigDecimal("amount")));
        e.setBalanceId(rs.getInt("balance_id"));
        int listId = rs.getInt("shopping_list_id");
        e.setShoppingListId(rs.wasNull() ? null : listId);
        return e;
    }

    private Balance mapBalance(ResultSet rs) throws SQLException {
        Balance b = new Balance();
        b.setId(rs.getInt("id"));
        b.setTotalSpent(fromDecimal(rs.getBigDecimal("total_spent")));
        b.setUserId(rs.getInt("user_id"));
        return b;
    }

    // ------------------------------------------------------------------ helper

    private static BigDecimal toDecimal(double value) {
        return BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP);
    }

    /** Conversione DECIMAL(10,2) -> double. */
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
