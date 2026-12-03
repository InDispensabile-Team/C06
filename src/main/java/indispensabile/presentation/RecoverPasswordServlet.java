package indispensabile.presentation;

import static indispensabile.presentation.ServletSupport.forwardWithError;
import static indispensabile.presentation.ServletSupport.safeForward;

import indispensabile.logic.AuthProfileControl;
import indispensabile.logic.exception.DataAccessException;
import indispensabile.logic.exception.ValidationException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Servlet /recover-password (RF_GPR_06). Parametro: email.
 * Il messaggio di successo e' identico per email registrate e non (nessuna enumerazione account).
 */
@WebServlet("/recover-password")
public class RecoverPasswordServlet extends AuthServletBase {

    private static final long serialVersionUID = 1L;

    static final String VIEW = "/WEB-INF/views/recover-password.jsp";
    static final String MSG_LINK_SENT = "Se l'email e' registrata, riceverai il link di reset";

    /** Costruttore di produzione: wiring lazy in init(). */
    public RecoverPasswordServlet() {
        super();
    }

    /** Costruttore per iniezione (test). @pre control != null */
    RecoverPasswordServlet(AuthProfileControl control) {
        super(control);
    }

    /** @post forward al form di recupero */
    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) {
        safeForward(req, resp, VIEW);
    }

    /**
     * @pre parametro email
     * @post forward alla view con attributo success oppure error
     */
    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) {
        try {
            control.requestPasswordReset(req.getParameter("email"));
            req.setAttribute(ATTR_SUCCESS, MSG_LINK_SENT);
            safeForward(req, resp, VIEW);
        } catch (ValidationException e) {
            forwardWithError(req, resp, VIEW, e.getMessage());
        } catch (DataAccessException e) {
            forwardWithError(req, resp, VIEW, DB_ERROR_MESSAGE);
        }
    }
}
