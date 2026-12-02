package indispensabile.logic;

import indispensabile.model.Meal;
import indispensabile.model.WeeklyMenu;
import indispensabile.persistence.InDispensabileDAO;
import java.time.Clock;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

/**
 * Controller piano alimentare (UC_GIA_*). Subject dell'Observer Push (UC_GIA_02 / RF_GIA_04).
 * Ordine tassativo di registrazione: 1° attach(pantryControl), 2° attach(shoppingListControl);
 * la registrazione e' a carico del wiring (listener di avvio), non di questo costruttore.
 * Scheletro Onda 1.
 */
public class MealPlanControl extends Subject {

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
     * Delega alla Facade la generazione asincrona del piano (UC_GIA_01).
     *
     * @pre userId > 0 (da sessione)
     * @post future con WeeklyMenu salvato (DAO.saveWeeklyMenu)
     * @throws indispensabile.logic.exception.DataAccessException (nel future) se errore DB o timeout
     */
    public CompletableFuture<WeeklyMenu> generateWeeklyPlan(int userId) {
        throw new UnsupportedOperationException("TODO Onda 1");
    }

    /**
     * Registra il consumo senza rettifica delle dosi: equivale a
     * {@code recordMealConsumption(userId, meal, null)}.
     *
     * @pre vedi {@link #recordMealConsumption(int, Meal, Map)}
     * @post vedi {@link #recordMealConsumption(int, Meal, Map)}
     * @throws indispensabile.logic.exception.ValidationException se pasto nullo o gia' consumato
     * @throws indispensabile.logic.exception.DataAccessException se errore DB (rollback)
     */
    public void recordMealConsumption(int userId, Meal meal) {
        recordMealConsumption(userId, meal, null);
    }

    /**
     * Registra il consumo di un pasto (UC_GIA_02 / RF_GIA_04) con eventuale rettifica delle dosi (RF_GDP_07).
     * Da implementare in Onda 1 in UNA transazione ACID: DAO.markMealConsumed(meal.getId(), userId),
     * poi notifyObservers(meal) nell'ordine PantryControl (scala/rimuove dosi) e poi
     * ShoppingListControl (aggiunge esauriti, RF_GDP_09); rollback completo in caso di errore.
     *
     * @param userId          id utente dalla sessione
     * @param meal            pasto da consumare
     * @param rectifiedDoses  opzionale (null/vuota = dosi della ricetta): chiave = {@code foodId}
     *                        dell'ingrediente (un solo valore per alimento), valore = dose effettiva consumata (deve essere &gt; 0)
     * @pre userId > 0 (da sessione), meal != null e non gia' consumato (TC_GIA_RCP_01),
     *      pasto dell'utente, ogni dose rettificata > 0 (TC_GIA_RCP_03)
     * @post meal.is_consumed = true, dispensa scalata con le dosi (rettificate o originali), lista spesa aggiornata
     * @throws indispensabile.logic.exception.ValidationException se pasto nullo/gia' consumato/non dell'utente,
     *         dose rettificata <= 0 o ingredienti non disponibili (TC_GIA_RCP_04)
     * @throws indispensabile.logic.exception.DataAccessException se errore DB (rollback, TC_GIA_RCP_05)
     */
    public void recordMealConsumption(int userId, Meal meal, Map<Integer, Double> rectifiedDoses) {
        throw new UnsupportedOperationException("TODO Onda 1");
    }
}
