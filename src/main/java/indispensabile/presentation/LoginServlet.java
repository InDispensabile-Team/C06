package indispensabile.presentation;

import static indispensabile.presentation.ServletSupport.forwardWithError;
import static indispensabile.presentation.ServletSupport.moveFlashToRequest;
import static indispensabile.presentation.ServletSupport.safeForward;
import static indispensabile.presentation.ServletSupport.safeRedirect;
import static indispensabile.presentation.ServletSupport.sessionUserId;

import indispensabile.logic.AuthProfileControl;
import indispensabile.logic.exception.AccountLockedException;
import indispensabile.logic.exception.AuthenticationException;
import indispensabile.logic.exception.DataAccessException;
import indispensabile.logic.exception.ValidationException;
import indispensabile.model.User;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

/** Servlet /login (UC_GPR_*): autenticazione con lockout brute-force. Parametri: email, password. */
@WebServlet("/login")
public class LoginServlet extends AuthServletBase {

    private static final long serialVersionUID = 1L;

    static final String VIEW = "/WEB-INF/views/login.jsp";
    static final String ATTR_USERNAME = "username";
    /** Attributo di sessione (Boolean) letto dalle JSP come ${sessionScope.onboardingCompleted}. */
    static final String ATTR_ONBOARDING_COMPLETED = "onboardingCompleted";

    /** Costruttore di produzione: wiring lazy in init(). */
    public LoginServlet() {
        super();
    }

    /** Costruttore per iniezione (test). @pre control != null */
    LoginServlet(AuthProfileControl control) {
        super(control);
    }

    /**
     * @pre nessuna
     * @post utente gia' autenticato: redirect a /home; altrimenti forward al form di login
     */
    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) {
        if (sessionUserId(req) != null) {
            safeRedirect(resp, req.getContextPath() + HOME_PATH);
            return;
        }
        moveFlashToRequest(req, ATTR_ERROR, ATTR_SUCCESS);
        safeForward(req, resp, VIEW);
    }

    /**
     * @pre parametri email e password
     * @post successo: nuova sessione con userId/username/onboardingCompleted e redirect a /home;
     *       errore: forward al form con messaggio (nessuna sessione creata)
     */
    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) {
        try {
            User user = control.login(req.getParameter("email"), req.getParameter("password"));
            HttpSession old = req.getSession(false);
            if (old != null) {
                old.invalidate(); // previene session fixation
            }
            HttpSession session = req.getSession(true);
            session.setAttribute(AuthFilter.SESSION_USER_ID, user.getId());
            session.setAttribute(ATTR_USERNAME, user.getUsername());
            session.setAttribute(ATTR_ONBOARDING_COMPLETED, user.isOnboardingCompleted());
            safeRedirect(resp, req.getContextPath() + HOME_PATH);
        } catch (AccountLockedException | AuthenticationException | ValidationException e) {
            forwardWithError(req, resp, VIEW, e.getMessage());
        } catch (DataAccessException e) {
            forwardWithError(req, resp, VIEW, DB_ERROR_MESSAGE);
        }
    }
}
