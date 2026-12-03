package indispensabile.presentation;

import static indispensabile.presentation.ServletSupport.forwardWithError;
import static indispensabile.presentation.ServletSupport.safeForward;
import static indispensabile.presentation.ServletSupport.safeRedirect;

import indispensabile.logic.AuthProfileControl;
import indispensabile.logic.exception.DataAccessException;
import indispensabile.logic.exception.ValidationException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.List;

/**
 * Servlet /register (SC_GPR_01). Parametri: username, email, password, confirmPassword, gdpr.
 * Dopo la registrazione redirect (PRG) a /login con messaggio flash "success".
 */
@WebServlet("/register")
public class RegisterServlet extends AuthServletBase {

    private static final long serialVersionUID = 1L;

    static final String VIEW = "/WEB-INF/views/register.jsp";
    static final String MSG_PASSWORD_MISMATCH = "Le password non coincidono";
    static final String MSG_GDPR_REQUIRED = "Devi accettare Termini e Condizioni e Privacy Policy";
    static final String MSG_REGISTERED = "Registrazione completata: ora puoi accedere";

    /** Costruttore di produzione: wiring lazy in init(). */
    public RegisterServlet() {
        super();
    }

    /** Costruttore per iniezione (test). @pre control != null */
    RegisterServlet(AuthProfileControl control) {
        super(control);
    }

    /** @post forward al form di registrazione */
    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) {
        safeForward(req, resp, VIEW);
    }

    /**
     * @pre parametri del form
     * @post successo: redirect a /login con flash success; errore: forward al form con messaggio
     */
    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) {
        try {
            String password = req.getParameter("password");
            if (password == null || !password.equals(req.getParameter("confirmPassword"))) {
                throw new ValidationException(MSG_PASSWORD_MISMATCH);
            }
            if (!"true".equals(req.getParameter("gdpr"))) {
                throw new ValidationException(MSG_GDPR_REQUIRED);
            }
            control.registerUser(req.getParameter("username"), req.getParameter("email"), password, List.of());
            req.getSession(true).setAttribute(ATTR_SUCCESS, MSG_REGISTERED);
            safeRedirect(resp, req.getContextPath() + AuthFilter.LOGIN_PATH);
        } catch (ValidationException e) {
            forwardWithError(req, resp, VIEW, e.getMessage());
        } catch (DataAccessException e) {
            forwardWithError(req, resp, VIEW, DB_ERROR_MESSAGE);
        }
    }
}
