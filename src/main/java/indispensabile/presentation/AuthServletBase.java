package indispensabile.presentation;

import indispensabile.logic.AuthProfileControl;
import indispensabile.persistence.InDispensabileDAO;
import jakarta.servlet.http.HttpServlet;
import java.time.Clock;

/**
 * Base comune delle Servlet GPR: wiring lazy di {@link AuthProfileControl} (produzione)
 * o iniezione via costruttore package-private (test). Nessuna logica di dominio.
 */
abstract class AuthServletBase extends HttpServlet {

    private static final long serialVersionUID = 1L;

    static final String HOME_PATH = "/home";
    static final String ATTR_ERROR = "error";
    static final String ATTR_SUCCESS = "success";
    static final String DB_ERROR_MESSAGE = "Errore di autenticazione: riprovare piu' tardi";
    static final String UNAVAILABLE_MESSAGE = "Funzione non ancora disponibile";

    protected transient AuthProfileControl control;

    /** Costruttore di produzione: wiring lazy in init(). */
    protected AuthServletBase() {
        // inizializzazione lazy in init()
    }

    /**
     * Costruttore per iniezione (test).
     *
     * @pre control != null
     */
    protected AuthServletBase(AuthProfileControl control) {
        this.control = control;
    }

    @Override
    public void init() {
        if (control == null) {
            control = new AuthProfileControl(new InDispensabileDAO(), Clock.systemDefaultZone());
        }
    }
}
