package indispensabile.logic;

import indispensabile.model.PantryItem;
import java.sql.Connection;
import java.util.List;

/**
 * Contesto della transazione di consumo pasto (UC_GIA_02 / RF_GIA_04) passato agli Observer
 * transazionali: trasporta la Connection della transazione corrente, lo userId di sessione e lo
 * stato della dispensa dopo lo scalamento (le scritture non ancora committate non sono visibili
 * dalle altre connessioni, quindi l'Observer successivo lo legge da qui).
 */
public final class MealConsumptionContext {

    private final Connection connection;
    private final int userId;
    private List<PantryItem> pantryAfter;

    /**
     * @pre connection != null, userId > 0
     * @post contesto inizializzato senza stato dispensa
     * @throws IllegalArgumentException se connection e' null o userId <= 0
     */
    public MealConsumptionContext(Connection connection, int userId) {
        if (connection == null || userId <= 0) {
            throw new IllegalArgumentException("connection e userId validi richiesti");
        }
        this.connection = connection;
        this.userId = userId;
    }

    /** Connessione della transazione corrente (autoCommit=false, gestita da executeInTransaction). */
    public Connection getConnection() {
        return connection;
    }

    /** Utente di sessione per cui si consuma il pasto. */
    public int getUserId() {
        return userId;
    }

    /** Dispensa dopo lo scalamento oppure null se nessun observer l'ha ancora pubblicata. */
    public List<PantryItem> getPantryAfter() {
        return pantryAfter;
    }

    /**
     * @pre nessuna
     * @post stato dispensa post-scalamento disponibile agli observer successivi
     */
    public void setPantryAfter(List<PantryItem> pantryAfter) {
        this.pantryAfter = pantryAfter;
    }
}
