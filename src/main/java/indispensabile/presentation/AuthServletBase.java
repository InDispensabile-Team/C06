package indispensabile.presentation;

import static indispensabile.presentation.ServletSupport.forwardWithError;
import static indispensabile.presentation.ServletSupport.safeRedirect;

import indispensabile.logic.AuthProfileControl;
import indispensabile.logic.exception.DataAccessException;
import indispensabile.logic.exception.ValidationException;
import indispensabile.persistence.InDispensabileDAO;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.time.Clock;

/**
 * Base comune delle Servlet GPR: wiring lazy di {@link AuthProfileControl} (produzione)
 * o iniezione via costruttore package-private (test). Nessuna logica di dominio.
 */
abstract class AuthServletBase extends HttpServlet {

    private static final long serialVersionUID = 1L;

    @FunctionalInterface
    protected interface FormAction {
        void execute();
    }

    static final String HOME_PATH = "/home";
    static final String ATTR_ERROR = "error";
    static final String ATTR_SUCCESS = "success";
    static final String DB_ERROR_MESSAGE = "Errore di autenticazione: riprovare piu' tardi";
    static final String UNAVAILABLE_MESSAGE = "Funzione non ancora disponibile";
    static final String MSG_PASSWORD_MISMATCH = "Le password non coincidono";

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

    protected String readMatchingPassword(HttpServletRequest req, HttpServletResponse resp, String view) {
        String password = req.getParameter("password");
        if (password == null || !password.equals(req.getParameter("confirmPassword"))) {
            forwardWithError(req, resp, view, MSG_PASSWORD_MISMATCH);
            return null;
        }
        return password;
    }

    protected void handleAuthFormPost(
            HttpServletRequest req,
            HttpServletResponse resp,
            String view,
            String successMessage,
            FormAction action) {
        try {
            action.execute();
            req.getSession(true).setAttribute(ATTR_SUCCESS, successMessage);
            safeRedirect(resp, req.getContextPath() + AuthFilter.LOGIN_PATH);
        } catch (ValidationException e) {
            forwardWithError(req, resp, view, e.getMessage());
        } catch (DataAccessException e) {
            forwardWithError(req, resp, view, DB_ERROR_MESSAGE);
        } catch (UnsupportedOperationException e) {
            forwardWithError(req, resp, view, UNAVAILABLE_MESSAGE);
        }
    }
}
