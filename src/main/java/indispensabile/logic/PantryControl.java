package indispensabile.logic;

import indispensabile.logic.exception.DataAccessException;
import indispensabile.logic.exception.ValidationException;
import indispensabile.model.Food;
import indispensabile.model.Meal;
import indispensabile.model.PantryItem;
import indispensabile.model.RecipeIngredient;
import indispensabile.model.enums.FoodCategory;
import indispensabile.model.enums.UnitType;
import indispensabile.persistence.InDispensabileDAO;
import java.sql.SQLException;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Controller dispensa (UC_GDP_*) e primo Observer del consumo pasto (RF_GDP_02/RF_GDP_08).
 */
public class PantryControl implements TransactionalObserver, NotifyingUserAware {

    /** Messaggio esatto per dati di inserimento/modifica non validi (UC_GDP_01). */
    public static final String INVALID_DATA_MESSAGE = "Dati inseriti invalidi, riprovare";
    /** Messaggio per elemento di dispensa inesistente o non appartenente all'utente. */
    public static final String ITEM_NOT_FOUND_MESSAGE = "Elemento di dispensa inesistente";

    private final InDispensabileDAO dao;
    private final Clock clock;

    /** Utente associato al thread corrente durante la notifica Observer (Observer.update non porta userId). */
    private final ObserverContext observerContext = new ObserverContext();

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
     * Giacenza disponibile (non scaduta, quantita' > 0) per l'utente, ordinata per scadenza.
     *
     * @pre userId > 0
     * @post nessuna modifica di stato
     * @throws ValidationException se userId <= 0
     * @throws indispensabile.logic.exception.DataAccessException in caso di errore DB
     */
    public List<PantryItem> getAvailableStock(int userId) {
        requireUser(userId);
        LocalDate today = LocalDate.now(clock);
        List<PantryItem> out = new ArrayList<>();
        for (PantryItem p : dao.findPantryByUser(userId)) {
            if (p.getQuantity() > 0 && !p.getExpirationDate().isBefore(today)) {
                out.add(p);
            }
        }
        return out;
    }

    /**
     * Elementi in scadenza nelle prossime 24 ore: delega a {@link #getExpiringItems(int, int)} con days = 1.
     *
     * @pre userId > 0
     * @post nessuna modifica di stato
     * @throws ValidationException se userId <= 0
     * @throws indispensabile.logic.exception.DataAccessException in caso di errore DB
     */
    public List<PantryItem> getExpiringItems(int userId) {
        return getExpiringItems(userId, 1);
    }

    /**
     * Elementi con scadenza <= oggi + days (Clock), inclusi quelli gia' scaduti (coerente con RF_GDP_05).
     * Usa DAO.findExpiringItems(userId, oggi + days - 1) (il DAO aggiunge 1 giorno).
     *
     * @pre userId > 0, days >= 0
     * @post nessuna modifica di stato
     * @throws ValidationException se userId <= 0 o days < 0
     * @throws indispensabile.logic.exception.DataAccessException in caso di errore DB
     */
    public List<PantryItem> getExpiringItems(int userId, int days) {
        requireUser(userId);
        if (days < 0) {
            throw new ValidationException("Il numero di giorni non puo' essere negativo");
        }
        return dao.findExpiringItems(userId, LocalDate.now(clock).plusDays(days - 1L));
    }

    /**
     * Aggiunge un alimento in dispensa (findFoodByName; se nuovo saveFood con categoria OTHER, unita' PIECES).
     *
     * @pre userId > 0, foodName non vuoto, quantity > 0, scadenza >= oggi
     * @post PantryItem persistito per l'utente
     * @throws ValidationException ("Dati inseriti invalidi, riprovare") se dati non validi
     * @throws indispensabile.logic.exception.DataAccessException in caso di errore DB
     */
    public PantryItem addPantryItem(int userId, String foodName, double quantity, LocalDate expirationDate) {
        if (userId <= 0 || foodName == null || foodName.isBlank() || isNotPositive(quantity)
                || expirationDate == null || expirationDate.isBefore(LocalDate.now(clock))) {
            throw new ValidationException(INVALID_DATA_MESSAGE);
        }
        String name = foodName.trim();
        Food food = dao.findFoodByName(name).orElse(null);
        if (food == null) {
            food = new Food(name, FoodCategory.OTHER, UnitType.PIECES, 0.0);
            dao.saveFood(food);
        }
        PantryItem item = new PantryItem(quantity, expirationDate, userId, food.getId());
        item.setFood(food);
        dao.savePantryItem(item);
        return item;
    }

    /**
     * Aggiorna la quantita' di un elemento (0 comporta rimozione, RF_GDP_08).
     *
     * @pre userId > 0, itemId > 0, newQuantity >= 0 e finita, elemento dell'utente
     * @post quantita' aggiornata o elemento rimosso se 0
     * @throws ValidationException se quantita' negativa/non valida o item inesistente/non dell'utente
     * @throws indispensabile.logic.exception.DataAccessException in caso di errore DB
     */
    public void updateItemQuantity(int userId, int itemId, double newQuantity) {
        requireUser(userId);
        if (itemId <= 0 || Double.isNaN(newQuantity) || Double.isInfinite(newQuantity) || newQuantity < 0) {
            throw new ValidationException(INVALID_DATA_MESSAGE);
        }
        PantryItem stored = requireOwned(userId, itemId);
        if (newQuantity == 0.0) {
            dao.deletePantryItem(itemId);
            return;
        }
        stored.setQuantity(newQuantity);
        persistUpdate(stored);
    }

    /**
     * Modifica quantita' e data di scadenza di un elemento (SC_GDP_02). L'alimento associato non cambia.
     *
     * @pre userId > 0, item != null con id > 0, quantity > 0, expirationDate >= oggi, elemento dell'utente
     * @post elemento aggiornato
     * @throws ValidationException ("Dati inseriti invalidi, riprovare") se dati non validi;
     *         ITEM_NOT_FOUND_MESSAGE se inesistente o non dell'utente
     * @throws indispensabile.logic.exception.DataAccessException in caso di errore DB
     */
    public void updatePantryItem(int userId, PantryItem item) {
        requireUser(userId);
        if (item == null || item.getId() <= 0 || isNotPositive(item.getQuantity())
                || item.getExpirationDate() == null || item.getExpirationDate().isBefore(LocalDate.now(clock))) {
            throw new ValidationException(INVALID_DATA_MESSAGE);
        }
        PantryItem stored = requireOwned(userId, item.getId());
        stored.setQuantity(item.getQuantity());
        stored.setExpirationDate(item.getExpirationDate());
        persistUpdate(stored);
    }

    /**
     * Elimina manualmente un elemento (alimento avariato, UC_GDP_03 Alt.1).
     *
     * @pre userId > 0, itemId > 0, elemento dell'utente
     * @post elemento rimosso
     * @throws ValidationException se item inesistente o non dell'utente
     * @throws indispensabile.logic.exception.DataAccessException in caso di errore DB
     */
    public void deletePantryItem(int userId, int itemId) {
        requireUser(userId);
        if (itemId <= 0) {
            throw new ValidationException(ITEM_NOT_FOUND_MESSAGE);
        }
        requireOwned(userId, itemId);
        if (!dao.deletePantryItem(itemId)) {
            throw new ValidationException(ITEM_NOT_FOUND_MESSAGE);
        }
    }

    /**
     * Associa al thread corrente l'utente per cui sta per essere notificato l'Observer (stesso meccanismo di
     * {@link ShoppingListControl#bindNotifyingUser(int)}). Da chiamare prima di {@code notifyObservers}, con
     * {@link #clearNotifyingUser()} in un finally.
     *
     * @pre userId > 0
     * @post update(Meal) usa userId sul thread corrente
     * @throws ValidationException se userId <= 0
     */
    @Override
    public void bindNotifyingUser(int userId) {
        observerContext.bind(userId);
    }

    /**
     * @pre nessuna
     * @post nessun utente associato al thread corrente
     */
    @Override
    public void clearNotifyingUser() {
        observerContext.clear();
    }

    /**
     * Observer (1o registrato): scala le dosi degli ingredienti del pasto e rimuove quelli a 0.
     * Usa l'utente associato con {@link #bindNotifyingUser(int)}.
     *
     * @pre meal != null; utente associato al thread
     * @post dosi scalate; ingredienti a 0 rimossi dalla dispensa
     * @throws ValidationException se meal null o nessun utente associato
     * @throws indispensabile.logic.exception.DataAccessException in caso di errore DB
     */
    @Override
    public void update(Meal meal) {
        update(observerContext.require(), meal, null);
    }

    /**
     * Logica di {@link #update(Meal)} con userId esplicito. Consuma prima le scorte a scadenza piu' vicina;
     * se le scorte non bastano consuma il disponibile (nessun errore: l'esaurimento e' gestito da
     * ShoppingListControl).
     *
     * @param rectifiedDoses opzionale: foodId -> dose effettiva (> 0); null/vuota = dosi della ricetta
     * @pre userId > 0, meal != null (ingredienti valorizzati o meal.getId() dell'utente)
     * @post dosi scalate; item scesi a 0 eliminati
     * @throws ValidationException se userId <= 0, meal null o dose rettificata non valida
     * @throws indispensabile.logic.exception.DataAccessException in caso di errore DB
     */
    public void update(int userId, Meal meal, Map<Integer, Double> rectifiedDoses) {
        try {
            scale(userId, meal, rectifiedDoses, new PantryWriter() {
                @Override
                public void delete(PantryItem p) {
                    dao.deletePantryItem(p.getId());
                }

                @Override
                public void update(PantryItem p) {
                    dao.updatePantryItem(p);
                }
            });
        } catch (SQLException e) {
            throw new DataAccessException("Errore di accesso ai dati", e);
        }
    }

    /**
     * Variante transazionale di {@link #update(Meal)} (Observer 1o): scrive tramite la Connection del contesto
     * (DAO.updatePantryItem/deletePantryItem con userId) e pubblica nel contesto lo stato della dispensa dopo lo
     * scalamento per l'Observer successivo.
     *
     * @pre ctx != null, meal != null (dosi del pasto gia' eventualmente rettificate)
     * @post dosi scalate/ingredienti a 0 rimossi nella transazione di ctx (non committati)
     * @throws ValidationException se meal null
     * @throws SQLException in caso di errore SQL (rollback a carico del chiamante)
     * @throws DataAccessException in caso di errore DB
     */
    @Override
    public void update(MealConsumptionContext ctx, Meal meal) throws SQLException {
        int userId = ctx.getUserId();
        List<PantryItem> after = scale(userId, meal, null, new PantryWriter() {
            @Override
            public void delete(PantryItem p) throws SQLException {
                dao.deletePantryItem(ctx.getConnection(), userId, p.getId());
            }

            @Override
            public void update(PantryItem p) throws SQLException {
                dao.updatePantryItem(ctx.getConnection(), userId, p);
            }
        });
        ctx.setPantryAfter(after);
    }

    /** Scrittura della dispensa (via DAO autonomo o via Connection transazionale). */
    private interface PantryWriter {
        void delete(PantryItem p) throws SQLException;

        void update(PantryItem p) throws SQLException;
    }

    private List<PantryItem> scale(int userId, Meal meal, Map<Integer, Double> rectifiedDoses, PantryWriter writer)
            throws SQLException {
        requireUser(userId);
        if (meal == null) {
            throw new ValidationException("Pasto non valido");
        }
        List<RecipeIngredient> ingredients = meal.getIngredients();
        if ((ingredients == null || ingredients.isEmpty()) && meal.getId() > 0) {
            ingredients = dao.findMealById(meal.getId(), userId).map(Meal::getIngredients).orElse(List.of());
        }
        if (ingredients == null || ingredients.isEmpty()) {
            return null;
        }
        List<PantryItem> pantry = dao.findPantryByUser(userId);
        for (RecipeIngredient ing : ingredients) {
            double remaining = ing.getRequiredQuantity();
            if (rectifiedDoses != null && rectifiedDoses.containsKey(ing.getFoodId())) {
                Double dose = rectifiedDoses.get(ing.getFoodId());
                if (dose == null || isNotPositive(dose)) {
                    throw new ValidationException("La dose rettificata deve essere maggiore di zero");
                }
                remaining = dose;
            }
            for (PantryItem p : pantry) {
                if (remaining <= 0) {
                    break;
                }
                if (p.getFoodId() != ing.getFoodId() || p.getQuantity() <= 0) {
                    continue;
                }
                double used = Math.min(remaining, p.getQuantity());
                p.decreaseQuantity(used);
                remaining -= used;
                if (p.isDepleted()) {
                    writer.delete(p);
                } else {
                    writer.update(p);
                }
            }
        }
        return pantry;
    }

    private PantryItem requireOwned(int userId, int itemId) {
        for (PantryItem p : dao.findPantryByUser(userId)) {
            if (p.getId() == itemId) {
                return p;
            }
        }
        throw new ValidationException(ITEM_NOT_FOUND_MESSAGE);
    }

    private void persistUpdate(PantryItem item) {
        if (!dao.updatePantryItem(item)) {
            throw new ValidationException(ITEM_NOT_FOUND_MESSAGE);
        }
    }

    private static void requireUser(int userId) {
        if (userId <= 0) {
            throw new ValidationException("Utente non valido");
        }
    }

    private static boolean isNotPositive(double v) {
        return Double.isNaN(v) || Double.isInfinite(v) || v <= 0;
    }
}
