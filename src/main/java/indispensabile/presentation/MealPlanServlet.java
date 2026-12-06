package indispensabile.presentation;

import static indispensabile.presentation.ServletSupport.moveFlashToRequest;
import static indispensabile.presentation.ServletSupport.safeForward;
import static indispensabile.presentation.ServletSupport.safeRedirect;
import static indispensabile.presentation.ServletSupport.sessionUserId;

import indispensabile.logic.AIPlanningFacade;
import indispensabile.logic.AuthProfileControl;
import indispensabile.logic.DefaultAIEngine;
import indispensabile.logic.MealPlanControl;
import indispensabile.logic.PantryControl;
import indispensabile.logic.ShoppingListControl;
import indispensabile.logic.exception.DataAccessException;
import indispensabile.logic.exception.ValidationException;
import indispensabile.model.Meal;
import indispensabile.model.WeeklyMenu;
import indispensabile.persistence.InDispensabileDAO;
import jakarta.servlet.AsyncContext;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.time.Clock;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Servlet /meal-plan (UC_GIA_01 / UC_GIA_02). Rotte: GET /meal-plan (visualizza), POST /meal-plan/generate
 * (generazione asincrona), POST /meal-plan/consume (consumo pasto). Lo user_id proviene solo dalla sessione;
 * nessuna logica di dominio o SQL: delega a {@link MealPlanControl}.
 */
@WebServlet(urlPatterns = {"/meal-plan", "/meal-plan/*"}, asyncSupported = true)
public class MealPlanServlet extends HttpServlet {

    private static final long serialVersionUID = 1L;
    private static final Logger LOGGER = Logger.getLogger(MealPlanServlet.class.getName());

    static final String VIEW = "/WEB-INF/views/meal-plan.jsp";
    static final String ATTR_FLASH_SUCCESS = "mealPlanSuccess";
    static final String ATTR_FLASH_ERROR = "mealPlanError";
    static final String ATTR_MENU = "weeklyMenu";
    static final String ATTR_DIETS = "dietStyles";
    static final String ATTR_CURRENT_DIET = "currentDiet";
    static final String ATTR_PANTRY_COUNT = "pantryCount";
    static final String DOSE_PREFIX = "dose_";
    static final String GENERATE_ERROR_MESSAGE = "Errore durante la generazione del piano: riprovare";
    /** Timeout del contesto asincrono (ms): leggermente sopra il timeout della Facade (29s). */
    static final long ASYNC_TIMEOUT_MS = 31_000L;

    private transient MealPlanControl control;

    /** Costruttore di produzione: wiring lazy in init(). */
    public MealPlanServlet() {
        // inizializzazione lazy in init()
    }

    /**
     * Costruttore per iniezione (test).
     *
     * @pre control != null
     */
    MealPlanServlet(MealPlanControl control) {
        this.control = control;
    }

    @Override
    public void init() {
        if (control == null) {
            control = ServletSupport.fromContext(this, AppContextListener.ATTR_MEAL_PLAN_CONTROL,
                    MealPlanControl.class);
            // dal contesto: gli Observer sono gia' registrati dal listener (nessun attach qui)
        }
        if (control == null) {
            Clock clock = Clock.systemDefaultZone();
            InDispensabileDAO dao = new InDispensabileDAO();
            AuthProfileControl auth = new AuthProfileControl(dao, clock);
            PantryControl pantry = new PantryControl(dao, clock);
            ShoppingListControl shopping = new ShoppingListControl(dao, clock);
            AIPlanningFacade facade = new AIPlanningFacade(auth, pantry, new DefaultAIEngine(clock), dao, clock);
            MealPlanControl mealPlan = new MealPlanControl(dao, facade, clock);
            // ORDINE OBBLIGATORIO: 1o PantryControl, 2o ShoppingListControl
            mealPlan.attach(pantry);
            mealPlan.attach(shopping);
            control = mealPlan;
        }
    }

    /**
     * Mostra il menu settimanale attivo.
     *
     * @pre sessione autenticata con attributo userId
     * @post forward alla view con attributi weeklyMenu (nullable) e dietStyles
     */
    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) {
        Integer userId = sessionUserId(req);
        if (userId == null) {
            safeRedirect(resp, req.getContextPath() + AuthFilter.LOGIN_PATH);
            return;
        }
        moveFlashToRequest(req, ATTR_FLASH_SUCCESS, ATTR_FLASH_ERROR);
        try {
            WeeklyMenu active = control.getActiveWeeklyMenu(userId).orElse(null);
            if (active != null) {
                req.setAttribute(ATTR_MENU, active);
            }
            req.setAttribute(ATTR_DIETS, control.getDietStyleCodes());
            // preseleziona lo stile del piano attivo; se assente, quello del profilo
            String menuDiet = active != null ? active.getDietPreference() : null;
            req.setAttribute(ATTR_CURRENT_DIET,
                    menuDiet != null && !menuDiet.isBlank() ? menuDiet : control.getProfileDiet(userId));
            req.setAttribute(ATTR_PANTRY_COUNT, control.getPantryItemCount(userId));
        } catch (DataAccessException e) {
            req.setAttribute(ATTR_FLASH_ERROR, ServletSupport.DB_ERROR_MESSAGE);
        } catch (ValidationException e) {
            req.setAttribute(ATTR_FLASH_ERROR, e.getMessage());
        }
        safeForward(req, resp, VIEW);
    }

    /**
     * Esegue generate (asincrono) o consume e redirect (PRG) a /meal-plan.
     *
     * @pre sessione autenticata con attributo userId
     * @post azione eseguita o messaggio di errore in sessione; redirect a /meal-plan
     */
    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) {
        Integer userId = sessionUserId(req);
        if (userId == null) {
            safeRedirect(resp, req.getContextPath() + AuthFilter.LOGIN_PATH);
            return;
        }
        HttpSession session = req.getSession(false);
        String action = resolveAction(req);
        if ("generate".equals(action)) {
            generate(req, resp, session, userId);
            return;
        }
        if ("consume".equals(action)) {
            consume(req, session, userId);
        } else {
            session.setAttribute(ATTR_FLASH_ERROR, "Azione non valida");
        }
        safeRedirect(resp, req.getContextPath() + "/meal-plan");
    }

    private static String resolveAction(HttpServletRequest req) {
        String path = req.getPathInfo();
        if (path != null && path.length() > 1) {
            return path.substring(1).toLowerCase(java.util.Locale.ROOT);
        }
        return req.getParameter("action");
    }

    private void generate(HttpServletRequest req, HttpServletResponse resp, HttpSession session, int userId) {
        String redirect = req.getContextPath() + "/meal-plan";
        CompletableFuture<?> future;
        try {
            future = control.generateWeeklyPlan(userId, req.getParameter("dietPreference"),
                    req.getParameter("temporaryExclusions"));
        } catch (ValidationException e) {
            session.setAttribute(ATTR_FLASH_ERROR, e.getMessage());
            safeRedirect(resp, redirect);
            return;
        }
        if (!req.isAsyncSupported()) {
            finish(future, session);
            safeRedirect(resp, redirect);
            return;
        }
        AsyncContext async = req.startAsync();
        async.setTimeout(ASYNC_TIMEOUT_MS);
        future.whenComplete((menu, ex) -> {
            try {
                storeOutcome(ex, session);
                safeRedirect(resp, redirect);
            } finally {
                completeQuietly(async);
            }
        });
    }

    private static void finish(CompletableFuture<?> future, HttpSession session) {
        try {
            future.join();
            storeOutcome(null, session);
        } catch (CompletionException e) {
            storeOutcome(e, session);
        }
    }

    private static void completeQuietly(AsyncContext async) {
        try {
            async.complete();
        } catch (IllegalStateException e) {
            LOGGER.log(Level.FINE, "Contesto asincrono gia' completato");
        }
    }

    private static void storeOutcome(Throwable ex, HttpSession session) {
        if (ex == null) {
            session.setAttribute(ATTR_FLASH_SUCCESS, "Piano alimentare generato");
            return;
        }
        Throwable cause = ex instanceof CompletionException && ex.getCause() != null ? ex.getCause() : ex;
        if (cause instanceof ValidationException) {
            session.setAttribute(ATTR_FLASH_ERROR, cause.getMessage());
        } else {
            LOGGER.log(Level.WARNING, "Generazione piano fallita: {0}", cause.getClass().getSimpleName());
            session.setAttribute(ATTR_FLASH_ERROR, GENERATE_ERROR_MESSAGE);
        }
    }

    private void consume(HttpServletRequest req, HttpSession session, int userId) {
        try {
            int mealId = ServletSupport.parseInt(req.getParameter("mealId"), "Pasto non valido");
            Map<Integer, Double> doses = new HashMap<>();
            for (Map.Entry<String, String[]> e : req.getParameterMap().entrySet()) {
                String key = e.getKey();
                String[] values = e.getValue();
                if (key.startsWith(DOSE_PREFIX) && values != null && values.length > 0
                        && values[0] != null && !values[0].isBlank()) {
                    int foodId = ServletSupport.parseInt(key.substring(DOSE_PREFIX.length()), "Pasto non valido");
                    doses.put(foodId, ServletSupport.parseDouble(values[0], MealPlanControl.INVALID_DOSE_MESSAGE));
                }
            }
            Meal meal = new Meal();
            meal.setId(mealId);
            control.recordMealConsumption(userId, meal, doses);
            session.setAttribute(ATTR_FLASH_SUCCESS, "Pasto registrato come consumato");
        } catch (ValidationException e) {
            session.setAttribute(ATTR_FLASH_ERROR, e.getMessage());
        } catch (DataAccessException e) {
            session.setAttribute(ATTR_FLASH_ERROR, MealPlanControl.DB_ERROR_MESSAGE);
        }
    }
}
