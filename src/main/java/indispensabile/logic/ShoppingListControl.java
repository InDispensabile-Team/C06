package indispensabile.logic;

import indispensabile.logic.exception.DataAccessException;
import indispensabile.logic.exception.ValidationException;
import indispensabile.model.Food;
import indispensabile.model.Meal;
import indispensabile.model.PantryItem;
import indispensabile.model.RecipeIngredient;
import indispensabile.model.ShoppingList;
import indispensabile.model.ShoppingListItem;
import indispensabile.model.enums.FoodCategory;
import indispensabile.model.enums.ShoppingListStatus;
import indispensabile.model.enums.UnitType;
import indispensabile.persistence.InDispensabileDAO;
import java.sql.SQLException;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Controller lista della spesa (UC_GLS_*) e secondo Observer del consumo pasto (RF_GDP_09).
 */
public class ShoppingListControl implements TransactionalObserver, NotifyingUserAware {

    /** Messaggio di lista vuota in visualizzazione (UC_GLS_04). */
    public static final String EMPTY_LIST_MESSAGE = "La tua lista è vuota.";
    /** Messaggio di blocco checkout con lista assente/non attiva/vuota (UC_GLS_06). */
    public static final String EMPTY_CHECKOUT_MESSAGE = "La tua lista della spesa è vuota";
    /** Messaggio di checkout riuscito (SC_GLS_08). */
    public static final String CHECKOUT_SUCCESS_MESSAGE = "Prodotti trasferiti con successo nella tua dispensa!";

    /** Lunghezza massima del nome prodotto (UC_GLS_05). */
    public static final int MAX_PRODUCT_NAME_LENGTH = 100;

    private final InDispensabileDAO dao;
    private final Clock clock;

    /** Utente associato al thread corrente durante la notifica Observer (Observer.update non porta userId). */
    private final ObserverContext observerContext = new ObserverContext();

    /**
     * @pre dao != null e clock != null
     * @post controller inizializzato
     * @throws IllegalArgumentException se una dipendenza e' null
     */
    public ShoppingListControl(InDispensabileDAO dao, Clock clock) {
        if (dao == null || clock == null) {
            throw new IllegalArgumentException("dao e clock non possono essere null");
        }
        this.dao = dao;
        this.clock = clock;
    }

    /**
     * Restituisce la lista attiva (DAO.findActiveShoppingListByUser; ne crea una con saveShoppingList se assente).
     *
     * @pre userId > 0
     * @post lista attiva esistente per l'utente
     * @throws ValidationException se userId <= 0
     * @throws indispensabile.logic.exception.DataAccessException in caso di errore DB
     */
    public ShoppingList getActiveShoppingList(int userId) {
        requireUser(userId);
        Optional<ShoppingList> existing = dao.findActiveShoppingListByUser(userId);
        if (existing.isPresent()) {
            return existing.get();
        }
        ShoppingList created = new ShoppingList(LocalDate.now(clock), userId);
        created.setStatus(ShoppingListStatus.ACTIVE);
        dao.saveShoppingList(created);
        return created;
    }

    /**
     * Voci della lista attiva dell'utente (UC_GLS_04). Se la lista e' vuota il chiamante deve mostrare
     * {@link #EMPTY_LIST_MESSAGE} (vedi {@link #getListMessage(int)}).
     *
     * @pre userId > 0
     * @post nessuna modifica oltre all'eventuale creazione della lista attiva
     * @return voci della lista attiva (eventualmente vuota)
     * @throws ValidationException se userId <= 0
     * @throws indispensabile.logic.exception.DataAccessException in caso di errore DB
     */
    public List<ShoppingListItem> getActiveShoppingListItems(int userId) {
        ShoppingList list = getActiveShoppingList(userId);
        return dao.findShoppingListItems(userId, list.getId());
    }

    /**
     * Messaggio da esporre per la lista dell'utente.
     *
     * @pre userId > 0
     * @post nessuna modifica
     * @return {@link #EMPTY_LIST_MESSAGE} se la lista attiva e' vuota, altrimenti null
     * @throws ValidationException se userId <= 0
     * @throws indispensabile.logic.exception.DataAccessException in caso di errore DB
     */
    public String getListMessage(int userId) {
        return getActiveShoppingListItems(userId).isEmpty() ? EMPTY_LIST_MESSAGE : null;
    }

    /**
     * Aggiunge una voce alla lista attiva (DAO.addShoppingListItem).
     *
     * @pre userId > 0, listId e' la lista attiva dell'utente, item != null con foodId esistente e quantityToBuy > 0
     * @post voce aggiunta alla lista dell'utente
     * @throws ValidationException se dati non validi, lista non attiva/inesistente o alimento inesistente
     * @throws indispensabile.logic.exception.DataAccessException in caso di errore DB
     */
    public ShoppingListItem addItem(int userId, int listId, ShoppingListItem item) {
        requireUser(userId);
        if (item == null) {
            throw new ValidationException("Voce della lista non valida");
        }
        requireQuantity(item.getQuantityToBuy());
        if (item.getFoodId() <= 0 || dao.findFoodById(item.getFoodId()).isEmpty()) {
            throw new ValidationException("Prodotto inesistente");
        }
        ShoppingList active = dao.findActiveShoppingListByUser(userId).orElse(null);
        if (active == null || active.getId() != listId) {
            throw new ValidationException("Lista della spesa attiva inesistente");
        }
        dao.addShoppingListItem(userId, listId, item);
        return item;
    }

    /**
     * Aggiunge alla lista attiva un prodotto indicato per nome (UC_GLS_05); se l'alimento non e' in
     * anagrafica viene creato con categoria OTHER e unita' PIECES.
     *
     * @pre userId > 0, productName non null/blank con lunghezza 1..100, quantity > 0, lista attiva esistente
     * @post voce presente nella lista attiva
     * @throws ValidationException se nome/quantita' non validi o lista attiva inesistente
     * @throws indispensabile.logic.exception.DataAccessException in caso di errore DB
     */
    public ShoppingListItem addItem(int userId, String productName, double quantity) {
        requireUser(userId);
        if (productName == null || productName.isBlank()) {
            throw new ValidationException("Il nome del prodotto e' obbligatorio");
        }
        String name = productName.trim();
        if (name.length() > MAX_PRODUCT_NAME_LENGTH) {
            throw new ValidationException("Il nome del prodotto non puo' superare "
                    + MAX_PRODUCT_NAME_LENGTH + " caratteri");
        }
        requireQuantity(quantity);
        ShoppingList active = dao.findActiveShoppingListByUser(userId).orElse(null);
        if (active == null) {
            throw new ValidationException("Lista della spesa attiva inesistente");
        }
        Food food = dao.findFoodByName(name).orElse(null);
        if (food == null) {
            food = new Food(name, FoodCategory.OTHER, UnitType.PIECES, 0.0);
            dao.saveFood(food);
        }
        ShoppingListItem item = new ShoppingListItem(quantity, active.getId(), food.getId());
        return addItem(userId, active.getId(), item);
    }

    /**
     * Rimuove una voce (DAO.removeShoppingListItem).
     *
     * @pre userId > 0, itemId > 0, voce presente nella lista attiva dell'utente
     * @post voce rimossa
     * @throws ValidationException se voce inesistente o non dell'utente
     * @throws indispensabile.logic.exception.DataAccessException in caso di errore DB
     */
    public void removeItem(int userId, int itemId) {
        requireUser(userId);
        if (itemId <= 0) {
            throw new ValidationException("Voce non valida");
        }
        ShoppingList active = dao.findActiveShoppingListByUser(userId).orElse(null);
        boolean inActive = active != null && dao.findShoppingListItems(userId, active.getId()).stream()
                .anyMatch(i -> i.getId() == itemId);
        if (!inActive || !dao.removeShoppingListItem(userId, itemId)) {
            throw new ValidationException("Voce inesistente nella tua lista della spesa");
        }
    }

    /**
     * Checkout transazionale (UC_GLS_06 / RF_GLS_05): DAO.completeShoppingListCheckout aggiorna lista,
     * dispensa, expense_record e balance in un'unica transazione. A successo il messaggio da esporre e'
     * {@link #CHECKOUT_SUCCESS_MESSAGE}.
     *
     * @pre userId > 0, listId > 0, purchasedItems != null e non vuoto (lista vuota -> errore, TC_GLS_CHK_01),
     *      ogni CheckoutItem con quantity > 0 (CHK_02) ed expirationDate != null e >= oggi (CHK_03, da Clock),
     *      totalSpent >= 0 (CHK_04)
     * @post lista COMPLETED, voci acquistate in dispensa, spesa registrata, balance aggiornato
     * @throws ValidationException se lista vuota/non attiva (messaggio {@link #EMPTY_CHECKOUT_MESSAGE}),
     *         quantita' <= 0, scadenza nulla o passata, totale negativo (nessuna modifica persistita)
     * @throws indispensabile.logic.exception.DataAccessException in caso di errore DB (rollback, lista resta ACTIVE)
     */
    public void checkoutShoppingList(int userId, int listId, List<CheckoutItem> purchasedItems, double totalSpent) {
        requireUser(userId);
        ShoppingList active = dao.findActiveShoppingListByUser(userId).orElse(null);
        if (active == null || active.getId() != listId || purchasedItems == null || purchasedItems.isEmpty()) {
            throw new ValidationException(EMPTY_CHECKOUT_MESSAGE);
        }
        List<ShoppingListItem> listItems = dao.findShoppingListItems(userId, listId);
        if (listItems.isEmpty()) {
            throw new ValidationException(EMPTY_CHECKOUT_MESSAGE);
        }
        Set<Integer> listFoodIds = new HashSet<>();
        for (ShoppingListItem li : listItems) {
            listFoodIds.add(li.getFoodId());
        }
        LocalDate today = LocalDate.now(clock);
        List<String> errors = new ArrayList<>();
        List<PantryItem> toStock = new ArrayList<>();
        for (CheckoutItem ci : purchasedItems) {
            if (ci == null || !listFoodIds.contains(ci.foodId())) {
                errors.add("Prodotto acquistato non presente nella tua lista della spesa");
                continue;
            }
            if (isNotPositive(ci.quantity())) {
                errors.add("La quantita' deve essere maggiore di zero");
            } else if (ci.expirationDate() == null) {
                errors.add("La data di scadenza e' obbligatoria");
            } else if (ci.expirationDate().isBefore(today)) {
                errors.add("La data di scadenza non puo' essere nel passato");
            } else {
                toStock.add(new PantryItem(ci.quantity(), ci.expirationDate(), userId, ci.foodId()));
            }
        }
        if (Double.isNaN(totalSpent) || Double.isInfinite(totalSpent) || totalSpent < 0) {
            errors.add("L'importo speso non puo' essere negativo");
        }
        if (!errors.isEmpty()) {
            throw new ValidationException(errors);
        }
        dao.completeShoppingListCheckout(userId, listId, totalSpent, toStock, today);
    }

    /**
     * Associa al thread corrente l'utente per cui sta per essere notificato l'Observer, perche'
     * {@link #update(Meal)} non riceve lo userId. Va chiamato da MealPlanControl prima di
     * {@code notifyObservers} e seguito da {@link #clearNotifyingUser()} in un finally.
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
     * Observer (2o registrato): aggiunge alla lista gli ingredienti esauriti dopo il consumo (RF_GDP_09).
     * Usa l'utente associato con {@link #bindNotifyingUser(int)}.
     *
     * @pre meal != null; PantryControl gia' notificato; utente associato al thread
     * @post ingredienti esauriti presenti nella lista attiva
     * @throws ValidationException se meal e' null o nessun utente e' associato
     * @throws indispensabile.logic.exception.DataAccessException in caso di errore DB
     */
    @Override
    public void update(Meal meal) {
        update(observerContext.require(), meal);
    }

    /**
     * Logica di {@link #update(Meal)} con userId esplicito: un ingrediente e' esaurito se non ha piu'
     * giacenza in dispensa; se non e' gia' in lista come non acquistato viene aggiunto con la quantita'
     * richiesta dalla ricetta.
     *
     * @pre userId > 0, meal != null; PantryControl gia' notificato
     * @post ingredienti esauriti presenti nella lista attiva
     * @throws ValidationException se userId <= 0 o meal null
     * @throws indispensabile.logic.exception.DataAccessException in caso di errore DB
     */
    public void update(int userId, Meal meal) {
        try {
            addDepleted(userId, meal, null, (listId, item) -> dao.addShoppingListItem(userId, listId, item));
        } catch (SQLException e) {
            throw new DataAccessException("Errore di accesso ai dati", e);
        }
    }

    /**
     * Variante transazionale di {@link #update(Meal)} (Observer 2o): legge la dispensa post-scalamento
     * pubblicata da PantryControl nel contesto e scrive in lista tramite la Connection della transazione
     * (DAO.addShoppingListItem con userId).
     * Limitazione: se l'utente non ha una lista attiva questa viene creata dal DAO in una transazione
     * autonoma (il DAO non espone una variante con Connection di saveShoppingList).
     *
     * @pre ctx != null, meal != null; PantryControl gia' notificato
     * @post ingredienti esauriti presenti nella lista attiva (non committati)
     * @throws ValidationException se meal null
     * @throws SQLException in caso di errore SQL (rollback a carico del chiamante)
     * @throws DataAccessException in caso di errore DB
     */
    @Override
    public void update(MealConsumptionContext ctx, Meal meal) throws SQLException {
        int userId = ctx.getUserId();
        addDepleted(userId, meal, ctx.getPantryAfter(),
                (listId, item) -> dao.addShoppingListItem(ctx.getConnection(), userId, listId, item));
    }

    /** Scrittura di una voce in lista (via DAO autonomo o via Connection transazionale). */
    private interface ListWriter {
        void add(int listId, ShoppingListItem item) throws SQLException;
    }

    private void addDepleted(int userId, Meal meal, List<PantryItem> pantryOverride, ListWriter writer)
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
            return;
        }
        List<PantryItem> pantry = pantryOverride != null ? pantryOverride : dao.findPantryByUser(userId);
        ShoppingList list = null;
        List<ShoppingListItem> current = null;
        for (RecipeIngredient ing : ingredients) {
            boolean available = pantry.stream()
                    .anyMatch(p -> p.getFoodId() == ing.getFoodId() && p.getQuantity() > 0);
            if (available) {
                continue;
            }
            if (list == null) {
                list = getActiveShoppingList(userId);
                current = dao.findShoppingListItems(userId, list.getId());
            }
            boolean alreadyListed = current.stream()
                    .anyMatch(i -> i.getFoodId() == ing.getFoodId() && !i.isBought());
            if (alreadyListed) {
                continue;
            }
            ShoppingListItem item = new ShoppingListItem(ing.getRequiredQuantity(), list.getId(), ing.getFoodId());
            writer.add(list.getId(), item);
            current.add(item);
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

    private static void requireQuantity(double quantity) {
        if (isNotPositive(quantity)) {
            throw new ValidationException("La quantita' deve essere maggiore di zero");
        }
    }
}
