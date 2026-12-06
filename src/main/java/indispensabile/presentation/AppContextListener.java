package indispensabile.presentation;

import indispensabile.logic.AIEngine;
import indispensabile.logic.AIPlanningFacade;
import indispensabile.logic.AuthProfileControl;
import indispensabile.logic.DefaultAIEngine;
import indispensabile.logic.EconomicControl;
import indispensabile.logic.GeminiAIEngine;
import indispensabile.logic.MealPlanControl;
import indispensabile.logic.PantryControl;
import indispensabile.logic.ShoppingListControl;
import indispensabile.persistence.DBConnection;
import indispensabile.persistence.InDispensabileDAO;
import jakarta.servlet.ServletContext;
import jakarta.servlet.ServletContextEvent;
import jakarta.servlet.ServletContextListener;
import jakarta.servlet.annotation.WebListener;
import java.time.Clock;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Composition root: istanzia una sola volta DAO, Controller, Facade e MealPlanControl, registra gli Observer
 * nell'ordine obbligatorio (1o PantryControl, 2o ShoppingListControl) e li espone come attributi del
 * ServletContext, cosi' tutte le Servlet condividono le stesse istanze.
 */
@WebListener
public class AppContextListener implements ServletContextListener {

    public static final String ATTR_DAO = "indispensabile.dao";
    public static final String ATTR_AUTH_PROFILE_CONTROL = "indispensabile.authProfileControl";
    public static final String ATTR_PANTRY_CONTROL = "indispensabile.pantryControl";
    public static final String ATTR_SHOPPING_LIST_CONTROL = "indispensabile.shoppingListControl";
    public static final String ATTR_ECONOMIC_CONTROL = "indispensabile.economicControl";
    public static final String ATTR_AI_PLANNING_FACADE = "indispensabile.aiPlanningFacade";
    public static final String ATTR_MEAL_PLAN_CONTROL = "indispensabile.mealPlanControl";

    private static final Logger LOGGER = Logger.getLogger(AppContextListener.class.getName());

    /**
     * @pre nessuna
     * @post tutti gli attributi ATTR_* sono presenti nel ServletContext; observer registrati in ordine
     * @throws RuntimeException se l'inizializzazione fallisce (il messaggio non contiene credenziali)
     */
    @Override
    public void contextInitialized(ServletContextEvent sce) {
        try {
            ServletContext ctx = sce.getServletContext();
            Clock clock = Clock.systemDefaultZone();
            DBConnection db = new DBConnection();
            InDispensabileDAO dao = new InDispensabileDAO(db);
            AuthProfileControl auth = new AuthProfileControl(dao, clock);
            PantryControl pantry = new PantryControl(dao, clock);
            ShoppingListControl shopping = new ShoppingListControl(dao, clock);
            EconomicControl economic = new EconomicControl(dao, clock);
            AIPlanningFacade facade = new AIPlanningFacade(auth, pantry,
                    createAiEngine(clock, System.getenv("GEMINI_API_KEY"), System.getenv("GEMINI_MODEL")), dao, clock);
            MealPlanControl mealPlan = new MealPlanControl(dao, facade, clock);
            // ORDINE OBBLIGATORIO: 1o PantryControl, 2o ShoppingListControl
            mealPlan.attach(pantry);
            mealPlan.attach(shopping);

            ctx.setAttribute(ATTR_DAO, dao);
            ctx.setAttribute(ATTR_AUTH_PROFILE_CONTROL, auth);
            ctx.setAttribute(ATTR_PANTRY_CONTROL, pantry);
            ctx.setAttribute(ATTR_SHOPPING_LIST_CONTROL, shopping);
            ctx.setAttribute(ATTR_ECONOMIC_CONTROL, economic);
            ctx.setAttribute(ATTR_AI_PLANNING_FACADE, facade);
            ctx.setAttribute(ATTR_MEAL_PLAN_CONTROL, mealPlan);
        } catch (RuntimeException e) {
            // solo il tipo dell'eccezione: il messaggio potrebbe contenere dettagli di connessione
            LOGGER.log(Level.SEVERE, "Inizializzazione applicazione fallita: {0}", e.getClass().getSimpleName());
            throw e;
        }
    }

    /**
     * Sceglie il motore IA: Gemini (con DefaultAIEngine come fallback) solo se la chiave e' presente.
     * La chiave arriva esclusivamente dall'ambiente e non viene mai loggata.
     *
     * @pre clock != null
     * @post GeminiAIEngine se apiKey non vuota, altrimenti DefaultAIEngine
     */
    static AIEngine createAiEngine(Clock clock, String apiKey, String model) {
        DefaultAIEngine local = new DefaultAIEngine(clock);
        if (apiKey == null || apiKey.isBlank()) {
            return local;
        }
        LOGGER.info("Motore IA: Gemini con fallback locale");
        return new GeminiAIEngine(apiKey, model, clock, local);
    }

    /**
     * @pre nessuna
     * @post gli attributi ATTR_* sono rimossi dal ServletContext
     */
    @Override
    public void contextDestroyed(ServletContextEvent sce) {
        ServletContext ctx = sce.getServletContext();
        for (String name : new String[] {ATTR_DAO, ATTR_AUTH_PROFILE_CONTROL, ATTR_PANTRY_CONTROL,
                ATTR_SHOPPING_LIST_CONTROL, ATTR_ECONOMIC_CONTROL, ATTR_AI_PLANNING_FACADE,
                ATTR_MEAL_PLAN_CONTROL}) {
            ctx.removeAttribute(name);
        }
    }
}
