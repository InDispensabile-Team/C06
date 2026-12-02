package indispensabile.logic;

import indispensabile.model.WeeklyMenu;
import indispensabile.persistence.InDispensabileDAO;
import java.time.Clock;
import java.util.concurrent.CompletableFuture;

/**
 * Facade per UC_GIA_01 / RF_GIA_03: orchestra AuthProfileControl, PantryControl, AIEngine e DAO.
 * Scheletro Onda 1.
 */
public class AIPlanningFacade {

    /** Numero massimo di rigenerazioni se un piatto contiene allergeni dell'utente. */
    public static final int MAX_RETRIES = 3;
    /** Timeout massimo di generazione in secondi (ODG_03 / RNF_P_01, < 30s). */
    public static final int TIMEOUT_SECONDS = 29;

    private final AuthProfileControl authProfileControl;
    private final PantryControl pantryControl;
    private final AIEngine aiEngine;
    private final InDispensabileDAO dao;
    private final Clock clock;

    /**
     * @pre tutte le dipendenze != null
     * @post facade inizializzata
     * @throws IllegalArgumentException se una dipendenza e' null
     */
    public AIPlanningFacade(AuthProfileControl authProfileControl, PantryControl pantryControl,
                            AIEngine aiEngine, InDispensabileDAO dao, Clock clock) {
        if (authProfileControl == null || pantryControl == null || aiEngine == null
                || dao == null || clock == null) {
            throw new IllegalArgumentException("le dipendenze non possono essere null");
        }
        this.authProfileControl = authProfileControl;
        this.pantryControl = pantryControl;
        this.aiEngine = aiEngine;
        this.dao = dao;
        this.clock = clock;
    }

    /**
     * Genera in modo asincrono il piano settimanale.
     * Da implementare in Onda 1: lettura profilo/allergeni/giacenza, chiamata AIEngine con timeout
     * {@link #TIMEOUT_SECONDS}, retry anti-allergeni fino a {@link #MAX_RETRIES} (rigenerazione dei
     * piatti con allergeni dell'utente), salvataggio transazionale via DAO.saveWeeklyMenu(WeeklyMenu, List).
     *
     * @pre userId > 0 (da sessione)
     * @post future completato con WeeklyMenu persistito (14 meal), senza allergeni dell'utente
     * @throws indispensabile.logic.exception.ValidationException (nel future) se ancora presenti allergeni dopo MAX_RETRIES
     * @throws indispensabile.logic.exception.DataAccessException (nel future) se errore DB o timeout IA
     */
    public CompletableFuture<WeeklyMenu> generateWeeklyPlan(int userId) {
        throw new UnsupportedOperationException("TODO Onda 1");
    }
}
