package indispensabile.logic;

import indispensabile.logic.exception.AuthenticationException;
import indispensabile.logic.exception.DataAccessException;
import indispensabile.logic.exception.ValidationException;
import indispensabile.model.Allergen;
import indispensabile.model.Meal;
import indispensabile.model.PantryItem;
import indispensabile.model.RecipeIngredient;
import indispensabile.model.User;
import indispensabile.model.WeeklyMenu;
import indispensabile.persistence.InDispensabileDAO;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Facade per UC_GIA_01 / RF_GIA_03: orchestra AuthProfileControl, PantryControl, AIEngine e DAO.
 * Esecuzione asincrona con timeout (RNF_P_01) e retry automatico anti-allergeni (MAX_RETRIES).
 */
public class AIPlanningFacade {

    /** Numero massimo di rigenerazioni se un piatto contiene allergeni dell'utente. */
    public static final int MAX_RETRIES = 3;
    /** Timeout massimo di generazione in secondi (ODG_03 / RNF_P_01, < 30s). */
    public static final int TIMEOUT_SECONDS = 29;
    /** Stile alimentare usato quando il chiamante non ne specifica uno. */
    public static final String DEFAULT_DIET = "OMNIVORE";
    /** Messaggio per timeout di generazione. */
    public static final String TIMEOUT_MESSAGE = "Generazione del piano non riuscita entro il tempo massimo: riprovare";
    /** Messaggio per stile alimentare non valido. */
    public static final String INVALID_DIET_MESSAGE = "Stile alimentare non valido";
    /** Messaggio per utente non valido. */
    public static final String INVALID_USER_MESSAGE = "Utente non valido";
    /** Messaggio se, esauriti i retry, restano allergeni. */
    public static final String ALLERGEN_MESSAGE =
            "Impossibile generare un piano privo dei tuoi allergeni: riprovare o modificare le esclusioni";

    /** Numero minimo di alimenti disponibili in dispensa per generare il piano. */
    public static final int MIN_PANTRY_ITEMS = 2;
    /** Messaggio se la dispensa contiene meno di {@link #MIN_PANTRY_ITEMS} alimenti. */
    public static final String NOT_ENOUGH_PANTRY_MESSAGE =
            "Aggiungi almeno 2 alimenti in dispensa prima di generare il piano alimentare.";

    private static final int PRIORITY_DAYS = 3;
    private static final int PLAN_DAYS = 7;

    private static final ExecutorService DEFAULT_EXECUTOR = Executors.newCachedThreadPool(r -> {
        Thread t = new Thread(r, "ai-planning");
        t.setDaemon(true);
        return t;
    });

    private final AuthProfileControl authProfileControl;
    private final PantryControl pantryControl;
    private final AIEngine aiEngine;
    private final InDispensabileDAO dao;
    private final Clock clock;
    private final Executor executor;
    private final long timeoutSeconds;

    /**
     * @pre tutte le dipendenze != null
     * @post facade inizializzata
     * @throws IllegalArgumentException se una dipendenza e' null
     */
    public AIPlanningFacade(AuthProfileControl authProfileControl, PantryControl pantryControl,
                            AIEngine aiEngine, InDispensabileDAO dao, Clock clock) {
        this(authProfileControl, pantryControl, aiEngine, dao, clock, DEFAULT_EXECUTOR, TIMEOUT_SECONDS);
    }

    /**
     * Costruttore con executor e timeout espliciti (test).
     *
     * @pre dipendenze != null, executor != null, timeoutSeconds > 0
     * @post facade inizializzata
     * @throws IllegalArgumentException se un vincolo e' violato
     */
    AIPlanningFacade(AuthProfileControl authProfileControl, PantryControl pantryControl, AIEngine aiEngine,
                     InDispensabileDAO dao, Clock clock, Executor executor, long timeoutSeconds) {
        if (authProfileControl == null || pantryControl == null || aiEngine == null
                || dao == null || clock == null || executor == null || timeoutSeconds <= 0) {
            throw new IllegalArgumentException("le dipendenze non possono essere null");
        }
        this.authProfileControl = authProfileControl;
        this.pantryControl = pantryControl;
        this.aiEngine = aiEngine;
        this.dao = dao;
        this.clock = clock;
        this.executor = executor;
        this.timeoutSeconds = timeoutSeconds;
    }

    /**
     * Genera il piano con stile ed esclusioni temporanee letti dal profilo utente
     * (stile del profilo assente -> {@link #DEFAULT_DIET}).
     *
     * @pre userId > 0 (da sessione)
     * @post vedi {@link #generateWeeklyPlan(int, String, String)}
     * @throws ValidationException (nel future) se userId non valido
     */
    public CompletableFuture<WeeklyMenu> generateWeeklyPlan(int userId) {
        return generateWeeklyPlan(userId, null, null);
    }

    /**
     * Genera in modo asincrono il piano settimanale: legge allergeni e giacenza, chiama AIEngine, sostituisce
     * i piatti con allergeni/esclusioni (fino a {@link #MAX_RETRIES} tentativi) e salva con
     * DAO.saveWeeklyMenu (transazione atomica).
     *
     * @param dietPreference       codice stile presente in diets.json; se blank/null si usa quello del profilo
     * @param temporaryExclusions  esclusioni temporanee separate da virgola; se null o blank si usano quelle del profilo
     * @pre userId > 0 (da sessione), dietPreference presente in diets.json
     * @post future completato con WeeklyMenu persistito (14 meal), senza allergeni dell'utente
     * @throws ValidationException (nel future) se input non valido o allergeni ancora presenti dopo MAX_RETRIES
     * @throws DataAccessException (nel future) se errore DB o timeout (&lt; 30s)
     */
    public CompletableFuture<WeeklyMenu> generateWeeklyPlan(int userId, String dietPreference,
                                                            String temporaryExclusions) {
        if (userId <= 0) {
            return CompletableFuture.failedFuture(new ValidationException(INVALID_USER_MESSAGE));
        }
        String diet;
        String exclusions = temporaryExclusions == null || temporaryExclusions.isBlank() ? null : temporaryExclusions;
        try {
            String requested = dietPreference;
            if (requested == null || requested.isBlank() || exclusions == null) {
                User profile = loadProfile(userId);
                if (requested == null || requested.isBlank()) {
                    String profileDiet = profile == null ? null : profile.getDietPreference();
                    requested = profileDiet == null || profileDiet.isBlank() ? DEFAULT_DIET : profileDiet;
                }
                if (exclusions == null && profile != null) {
                    exclusions = profile.getTemporaryExclusions();
                }
            }
            if (!authProfileControl.isValidDietStyle(requested)) {
                return CompletableFuture.failedFuture(new ValidationException(INVALID_DIET_MESSAGE));
            }
            diet = requested.trim();
        } catch (DataAccessException | ValidationException e) {
            return CompletableFuture.failedFuture(e);
        }
        final String dietCode = diet;
        final String exclusionsFinal = exclusions;
        CompletableFuture<WeeklyMenu> future = CompletableFuture
                .supplyAsync(() -> doGenerate(userId, dietCode, exclusionsFinal), executor);
        CompletableFuture<WeeklyMenu> timed = new CompletableFuture<>();
        future.whenComplete((menu, error) -> {
            if (error != null) {
                timed.completeExceptionally(error);
            } else {
                timed.complete(menu);
            }
        });
        timed.orTimeout(timeoutSeconds, TimeUnit.SECONDS);
        timed.whenComplete((menu, error) -> {
            if (error instanceof TimeoutException) {
                future.cancel(true);
            }
        });
        return timed.exceptionally(AIPlanningFacade::rethrowDomain);
    }

    /**
     * Codici degli stili alimentari (diets.json) per popolare la selezione in UI.
     *
     * @pre nessuna
     * @post lista non vuota non modificabile
     * @throws DataAccessException se diets.json manca o non e' valido
     */
    public List<String> getDietStyleCodes() {
        return authProfileControl.getDietStyleCodes();
    }

    /**
     * Stile alimentare salvato nel profilo (null se non impostato).
     *
     * @pre userId > 0
     * @post nessuna modifica
     * @throws ValidationException se l'utente non esiste
     * @throws DataAccessException se errore DB
     */
    public String getProfileDiet(int userId) {
        User profile = loadProfile(userId);
        return profile == null ? null : profile.getDietPreference();
    }

    /**
     * Numero di alimenti utilizzabili in dispensa (quantita' > 0, non scaduti).
     *
     * @pre userId > 0
     * @post nessuna modifica
     * @throws ValidationException se userId <= 0
     * @throws DataAccessException se errore DB
     */
    public int countAvailablePantryItems(int userId) {
        return pantryControl.getAvailableStock(userId).size();
    }

    private User loadProfile(int userId) {
        try {
            return authProfileControl.getDietaryProfile(userId);
        } catch (AuthenticationException e) {
            throw new ValidationException(INVALID_USER_MESSAGE);
        }
    }

    private static WeeklyMenu rethrowDomain(Throwable t) {
        Throwable cause = t instanceof CompletionException && t.getCause() != null ? t.getCause() : t;
        if (cause instanceof TimeoutException) {
            throw new DataAccessException(TIMEOUT_MESSAGE, cause);
        }
        if (cause instanceof ValidationException || cause instanceof DataAccessException) {
            throw (RuntimeException) cause;
        }
        throw new DataAccessException("Errore durante la generazione del piano", cause);
    }

    private WeeklyMenu doGenerate(int userId, String diet, String exclusions) {
        List<PantryItem> pantry = pantryControl.getAvailableStock(userId);
        if (pantry.size() < MIN_PANTRY_ITEMS) {
            throw new ValidationException(NOT_ENOUGH_PANTRY_MESSAGE);
        }
        List<Allergen> allergens = authProfileControl.getUserAllergens(userId);
        List<String> forbidden = FoodRestrictions.tokens(allergens, exclusions);
        Map<Integer, String> foodNames = new HashMap<>();
        for (PantryItem p : pantry) {
            if (p.getFood() != null) {
                foodNames.put(p.getFoodId(), p.getFood().getName());
            }
        }

        List<Meal> meals = new ArrayList<>(aiEngine.generateWeeklyMeals(diet, pantry, allergens, exclusions));
        if (meals.size() != 14 || meals.contains(null)) {
            throw new ValidationException("Il motore IA non ha restituito 14 pasti validi");
        }
        for (int attempt = 0; attempt < MAX_RETRIES; attempt++) {
            boolean replaced = false;
            for (int i = 0; i < meals.size(); i++) {
                if (FoodRestrictions.mealViolates(meals.get(i), forbidden, foodNames)) {
                    Meal repl = aiEngine.replaceMeal(meals.get(i), diet, pantry, allergens, exclusions);
                    if (repl == null) {
                        throw new ValidationException(ALLERGEN_MESSAGE);
                    }
                    meals.set(i, repl);
                    replaced = true;
                }
            }
            if (!replaced) {
                break;
            }
        }
        for (Meal m : meals) {
            if (FoodRestrictions.mealViolates(m, forbidden, foodNames)) {
                throw new ValidationException(ALLERGEN_MESSAGE);
            }
        }

        LocalDate start = LocalDate.now(clock);
        WeeklyMenu menu = new WeeklyMenu(start, start.plusDays(PLAN_DAYS - 1L), diet, userId);
        menu.setMeals(meals);
        List<PantryItem> prioritized = prioritizedItems(pantry, meals, start);
        menu.setPrioritizedItems(prioritized);
        List<Integer> ids = new ArrayList<>();
        for (PantryItem p : prioritized) {
            ids.add(p.getId());
        }
        dao.saveWeeklyMenu(menu, ids);
        return menu;
    }

    private static List<PantryItem> prioritizedItems(List<PantryItem> pantry, List<Meal> meals, LocalDate today) {
        Set<Integer> used = new HashSet<>();
        for (Meal m : meals) {
            for (RecipeIngredient ing : m.getIngredients()) {
                used.add(ing.getFoodId());
            }
        }
        LocalDate limit = today.plusDays(PRIORITY_DAYS);
        List<PantryItem> out = new ArrayList<>();
        for (PantryItem p : pantry) {
            if (used.contains(p.getFoodId()) && !p.getExpirationDate().isAfter(limit) && p.getId() > 0) {
                out.add(p);
            }
        }
        return out;
    }
}
