package indispensabile.logic;

import indispensabile.logic.exception.DataAccessException;
import indispensabile.logic.exception.ValidationException;
import indispensabile.model.Meal;
import indispensabile.model.PantryItem;
import indispensabile.model.RecipeIngredient;
import indispensabile.model.WeeklyMenu;
import indispensabile.persistence.InDispensabileDAO;
import java.sql.SQLException;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

/**
 * Controller piano alimentare (UC_GIA_*). Subject dell'Observer Push (UC_GIA_02 / RF_GIA_04).
 * Ordine tassativo di registrazione: 1o attach(pantryControl), 2o attach(shoppingListControl);
 * la registrazione e' a carico del wiring (listener di avvio/servlet), non di questo costruttore.
 */
public class MealPlanControl extends Subject {

    /** Messaggio esatto se mancano ingredienti in dispensa (TC_GIA_RCP_04). */
    public static final String MISSING_INGREDIENTS_MESSAGE =
            "Impossibile recuperare gli ingredienti: verificare la dispensa";
    /** Messaggio esatto per errori DB durante il consumo (TC_GIA_RCP_05). */
    public static final String DB_ERROR_MESSAGE = "Errore di aggiornamento dispensa: riprovare";
    /** Messaggio per pasto nullo, inesistente o non dell'utente. */
    public static final String INVALID_MEAL_MESSAGE = "Pasto non valido";
    /** Messaggio per pasto gia' consumato (TC_GIA_RCP_01). */
    public static final String ALREADY_CONSUMED_MESSAGE = "Il pasto e' gia' stato consumato";
    /** Messaggio per dose rettificata non valida (TC_GIA_RCP_03). */
    public static final String INVALID_DOSE_MESSAGE = "La dose rettificata deve essere maggiore di zero";
    /** Messaggio per utente non valido. */
    public static final String INVALID_USER_MESSAGE = "Utente non valido";

    private final InDispensabileDAO dao;
    private final AIPlanningFacade aiPlanningFacade;
    private final Clock clock;

    /**
     * @pre tutte le dipendenze != null
     * @post controller inizializzato
     * @throws IllegalArgumentException se una dipendenza e' null
     */
    public MealPlanControl(InDispensabileDAO dao, AIPlanningFacade aiPlanningFacade, Clock clock) {
        if (dao == null || aiPlanningFacade == null || clock == null) {
            throw new IllegalArgumentException("le dipendenze non possono essere null");
        }
        this.dao = dao;
        this.aiPlanningFacade = aiPlanningFacade;
        this.clock = clock;
    }

    /**
     * Delega alla Facade la generazione asincrona del piano (UC_GIA_01) con stile di default.
     *
     * @pre userId > 0 (da sessione)
     * @post future con WeeklyMenu salvato (DAO.saveWeeklyMenu)
     * @throws DataAccessException (nel future) se errore DB o timeout
     */
    public CompletableFuture<WeeklyMenu> generateWeeklyPlan(int userId) {
        return aiPlanningFacade.generateWeeklyPlan(userId);
    }

    /**
     * Delega alla Facade la generazione asincrona del piano con stile ed esclusioni indicati.
     *
     * @pre userId > 0 (da sessione), dietPreference presente in diets.json
     * @post future con WeeklyMenu salvato (DAO.saveWeeklyMenu)
     * @throws ValidationException (nel future) se input non valido o allergeni non eliminabili
     * @throws DataAccessException (nel future) se errore DB o timeout
     */
    public CompletableFuture<WeeklyMenu> generateWeeklyPlan(int userId, String dietPreference,
                                                            String temporaryExclusions) {
        return aiPlanningFacade.generateWeeklyPlan(userId, dietPreference, temporaryExclusions);
    }

    /**
     * Stili alimentari disponibili (letti da diets.json).
     *
     * @pre nessuna
     * @post lista non vuota non modificabile
     * @throws DataAccessException se diets.json manca o non e' valido
     */
    public List<String> getDietStyleCodes() {
        return aiPlanningFacade.getDietStyleCodes();
    }

    /**
     * Stile alimentare salvato nel profilo utente, per preselezionarlo in UI.
     *
     * @pre userId > 0
     * @post nessuna modifica
     * @return il codice stile o null se non impostato
     * @throws ValidationException se l'utente non e' valido
     * @throws DataAccessException in caso di errore DB
     */
    public String getProfileDiet(int userId) {
        requireUser(userId);
        return aiPlanningFacade.getProfileDiet(userId);
    }

    /**
     * Numero di alimenti utilizzabili in dispensa (soglia di generazione: {@link AIPlanningFacade#MIN_PANTRY_ITEMS}).
     *
     * @pre userId > 0
     * @post nessuna modifica
     * @throws ValidationException se userId <= 0
     * @throws DataAccessException in caso di errore DB
     */
    public int getPantryItemCount(int userId) {
        requireUser(userId);
        return aiPlanningFacade.countAvailablePantryItems(userId);
    }

    /**
     * Menu attivo dell'utente alla data odierna (Clock).
     *
     * @pre userId > 0
     * @post nessuna modifica
     * @return il menu attivo o Optional.empty()
     * @throws ValidationException se userId <= 0
     * @throws DataAccessException in caso di errore DB
     */
    public Optional<WeeklyMenu> getActiveWeeklyMenu(int userId) {
        requireUser(userId);
        return dao.findActiveWeeklyMenuByUser(userId, LocalDate.now(clock));
    }

    /**
     * Registra il consumo senza rettifica delle dosi: equivale a
     * {@code recordMealConsumption(userId, meal, null)}.
     *
     * @pre vedi {@link #recordMealConsumption(int, Meal, Map)}
     * @post vedi {@link #recordMealConsumption(int, Meal, Map)}
     * @throws ValidationException se pasto nullo o gia' consumato
     * @throws DataAccessException se errore DB
     */
    public void recordMealConsumption(int userId, Meal meal) {
        recordMealConsumption(userId, meal, null);
    }

    /**
     * Registra il consumo di un pasto (UC_GIA_02 / RF_GIA_04) con eventuale rettifica delle dosi (RF_GDP_07).
     * Se il pasto ha un id valido, stato e ingredienti sono riletti dal DAO (con controllo di appartenenza).
     * Il pasto e' marcato consumato (DAO.markMealConsumed) e quindi sono notificati gli Observer nell'ordine
     * di registrazione (PantryControl, poi ShoppingListControl) con un pasto le cui dosi sono quelle rettificate.
     *
     * @param userId          id utente dalla sessione
     * @param meal            pasto da consumare
     * @param rectifiedDoses  opzionale (null/vuota = dosi della ricetta): chiave = {@code foodId}
     *                        dell'ingrediente, valore = dose effettiva consumata (deve essere &gt; 0)
     * @pre userId > 0 (da sessione), meal != null e non gia' consumato, pasto dell'utente,
     *      ogni dose rettificata > 0
     * @post meal.is_consumed = true, dispensa scalata con le dosi (rettificate o originali), lista spesa aggiornata
     * @throws ValidationException se pasto nullo/gia' consumato/non dell'utente, dose rettificata &lt;= 0
     *         o ingredienti non disponibili ({@link #MISSING_INGREDIENTS_MESSAGE})
     * @throws DataAccessException ({@link #DB_ERROR_MESSAGE}) se errore DB
     */
    public void recordMealConsumption(int userId, Meal meal, Map<Integer, Double> rectifiedDoses) {
        requireUser(userId);
        if (meal == null) {
            throw new ValidationException(INVALID_MEAL_MESSAGE);
        }
        if (meal.isConsumed()) {
            throw new ValidationException(ALREADY_CONSUMED_MESSAGE);
        }
        validateDoses(rectifiedDoses);
        try {
            Meal source = resolveMeal(userId, meal);
            if (source.isConsumed()) {
                throw new ValidationException(ALREADY_CONSUMED_MESSAGE);
            }
            checkIngredientsAvailable(userId, source);
            Meal pushed = rectifiedCopy(source, rectifiedDoses);
            dao.<Void>executeInTransaction(c -> {
                if (!dao.markMealConsumed(c, source.getId(), userId)) {
                    throw new ValidationException(INVALID_MEAL_MESSAGE);
                }
                notifyInTransaction(new MealConsumptionContext(c, userId), pushed);
                return null;
            });
            source.setConsumed(true);
            meal.setConsumed(true);
        } catch (DataAccessException e) {
            throw new DataAccessException(DB_ERROR_MESSAGE, e);
        }
    }

    private Meal resolveMeal(int userId, Meal meal) {
        if (meal.getId() <= 0) {
            return meal;
        }
        return dao.findMealById(meal.getId(), userId)
                .orElseThrow(() -> new ValidationException(INVALID_MEAL_MESSAGE));
    }

    private void checkIngredientsAvailable(int userId, Meal source) {
        List<RecipeIngredient> ingredients = source.getIngredients();
        if (ingredients.isEmpty()) {
            return;
        }
        List<PantryItem> pantry = dao.findPantryByUser(userId);
        for (RecipeIngredient ing : ingredients) {
            boolean present = pantry.stream()
                    .anyMatch(p -> p.getFoodId() == ing.getFoodId() && p.getQuantity() > 0);
            if (!present) {
                throw new ValidationException(MISSING_INGREDIENTS_MESSAGE);
            }
        }
    }

    private static void validateDoses(Map<Integer, Double> doses) {
        if (doses == null) {
            return;
        }
        for (Double d : doses.values()) {
            if (d == null || d.isNaN() || d.isInfinite() || d <= 0) {
                throw new ValidationException(INVALID_DOSE_MESSAGE);
            }
        }
    }

    /** Copia del pasto con le dosi rettificate; non modifica il pasto persistito/passato. */
    private static Meal rectifiedCopy(Meal source, Map<Integer, Double> doses) {
        Meal copy = new Meal();
        copy.setId(source.getId());
        copy.setWeeklyMenuId(source.getWeeklyMenuId());
        copy.setConsumed(true);
        if (source.getName() != null) {
            copy.setName(source.getName());
        }
        if (source.getDay() != null) {
            copy.setDay(source.getDay());
        }
        if (source.getTime() != null) {
            copy.setTime(source.getTime());
        }
        for (RecipeIngredient ing : source.getIngredients()) {
            double qty = doses != null && doses.containsKey(ing.getFoodId())
                    ? doses.get(ing.getFoodId()) : ing.getRequiredQuantity();
            RecipeIngredient c = new RecipeIngredient(qty, ing.getMealId(), ing.getFoodId());
            c.setId(ing.getId());
            c.setFood(ing.getFood());
            copy.addIngredient(c);
        }
        return copy;
    }

    /**
     * Notifica gli observer nell'ordine di registrazione dentro la transazione corrente: i
     * {@link TransactionalObserver} operano sulla Connection del contesto, gli altri vengono notificati con
     * {@code update(Meal)} (con lo userId associato al thread se {@link NotifyingUserAware}).
     */
    private void notifyInTransaction(MealConsumptionContext ctx, Meal meal) throws SQLException {
        for (Observer o : getObservers()) {
            if (o instanceof TransactionalObserver t) {
                t.update(ctx, meal);
            } else if (o instanceof NotifyingUserAware aware) {
                aware.bindNotifyingUser(ctx.getUserId());
                try {
                    o.update(meal);
                } finally {
                    aware.clearNotifyingUser();
                }
            } else {
                o.update(meal);
            }
        }
    }

    private static void requireUser(int userId) {
        if (userId <= 0) {
            throw new ValidationException(INVALID_USER_MESSAGE);
        }
    }
}
