package indispensabile.logic;

import indispensabile.model.Meal;
import indispensabile.model.PantryItem;
import indispensabile.persistence.InDispensabileDAO;
import java.time.Clock;
import java.util.List;

/**
 * Controller dispensa (UC_GDP_*) e primo Observer del consumo pasto (RF_GDP_02/RF_GDP_08).
 * Scheletro Onda 1.
 */
public class PantryControl implements Observer {

    private final InDispensabileDAO dao;
    private final Clock clock;

    /**
     * @pre dao != null e clock != null
     * @post controller inizializzato
     * @throws IllegalArgumentException se una dipendenza e' null
     */
    public PantryControl(InDispensabileDAO dao, Clock clock) {
        if (dao == null || clock == null) {
            throw new IllegalArgumentException("dao e clock non possono essere null");
        }
        this.dao = dao;
        this.clock = clock;
    }

    /**
     * Giacenza disponibile (non scaduta) per l'utente.
     *
     * @pre userId > 0
     * @post nessuna modifica di stato
     * @throws indispensabile.logic.exception.DataAccessException in caso di errore DB
     */
    public List<PantryItem> getAvailableStock(int userId) {
        throw new UnsupportedOperationException("TODO Onda 1");
    }

    /**
     * Elementi in scadenza nelle prossime 24 ore: delega a {@link #getExpiringItems(int, int)} con days = 1.
     *
     * @pre userId > 0
     * @post nessuna modifica di stato
     * @throws indispensabile.logic.exception.DataAccessException in caso di errore DB
     */
    public List<PantryItem> getExpiringItems(int userId) {
        return getExpiringItems(userId, 1);
    }

    /**
     * Elementi in scadenza entro {@code days} giorni (calcolo basato su Clock).
     *
     * @pre userId > 0, days >= 0
     * @post nessuna modifica di stato
     * @throws indispensabile.logic.exception.ValidationException se days < 0
     * @throws indispensabile.logic.exception.DataAccessException in caso di errore DB
     */
    public List<PantryItem> getExpiringItems(int userId, int days) {
        throw new UnsupportedOperationException("TODO Onda 1");
    }

    /**
     * Aggiunge un alimento in dispensa (usa findFoodByName/saveFood del DAO se nuovo).
     *
     * @pre userId > 0, foodName non vuoto, quantity > 0, scadenza non nel passato
     * @post PantryItem persistito per l'utente
     * @throws indispensabile.logic.exception.ValidationException se dati non validi
     * @throws indispensabile.logic.exception.DataAccessException in caso di errore DB
     */
    public PantryItem addPantryItem(int userId, String foodName, double quantity, java.time.LocalDate expirationDate) {
        throw new UnsupportedOperationException("TODO Onda 1");
    }

    /**
     * Aggiorna la quantita' di un elemento (0 comporta rimozione, RF_GDP_08).
     *
     * @pre userId > 0, itemId > 0, newQuantity >= 0
     * @post quantita' aggiornata o elemento rimosso se 0
     * @throws indispensabile.logic.exception.ValidationException se quantita' negativa o item non dell'utente
     * @throws indispensabile.logic.exception.DataAccessException in caso di errore DB
     */
    public void updateItemQuantity(int userId, int itemId, double newQuantity) {
        throw new UnsupportedOperationException("TODO Onda 1");
    }

    /**
     * Modifica completa di un elemento di dispensa.
     *
     * @pre userId > 0, item != null con dati coerenti
     * @post elemento aggiornato
     * @throws indispensabile.logic.exception.ValidationException se dati non validi
     * @throws indispensabile.logic.exception.DataAccessException in caso di errore DB
     */
    public void updatePantryItem(int userId, PantryItem item) {
        throw new UnsupportedOperationException("TODO Onda 1");
    }

    /**
     * Elimina un elemento di dispensa.
     *
     * @pre userId > 0, itemId > 0
     * @post elemento rimosso
     * @throws indispensabile.logic.exception.ValidationException se item inesistente o non dell'utente
     * @throws indispensabile.logic.exception.DataAccessException in caso di errore DB
     */
    public void deletePantryItem(int userId, int itemId) {
        throw new UnsupportedOperationException("TODO Onda 1");
    }

    /**
     * Observer (1° registrato): scala le dosi degli ingredienti del pasto e rimuove quelli a 0.
     *
     * @pre meal != null con ingredienti valorizzati
     * @post dosi scalate; ingredienti a 0 rimossi dalla dispensa
     * @throws indispensabile.logic.exception.DataAccessException in caso di errore DB
     */
    @Override
    public void update(Meal meal) {
        throw new UnsupportedOperationException("TODO Onda 1");
    }
}
