package indispensabile.presentation;

import static indispensabile.presentation.ServletSupport.forwardWithError;
import static indispensabile.presentation.ServletSupport.safeForward;

import indispensabile.logic.AuthProfileControl;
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
        String password = readMatchingPassword(req, resp, VIEW);
        if (password == null) {
            return;
        }
        if (!"true".equals(req.getParameter("gdpr"))) {
            forwardWithError(req, resp, VIEW, MSG_GDPR_REQUIRED);
            return;
        }
        handleAuthFormPost(req, resp, VIEW, MSG_REGISTERED,
                () -> control.registerUser(req.getParameter("username"), req.getParameter("email"), password, List.of()));
    }
}
