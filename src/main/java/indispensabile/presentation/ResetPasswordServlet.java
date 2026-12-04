package indispensabile.presentation;

import static indispensabile.presentation.ServletSupport.safeForward;

import indispensabile.logic.AuthProfileControl;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/** Servlet /reset-password (RF_GPR_06). Parametri: token, password, confirmPassword. */
@WebServlet("/reset-password")
public class ResetPasswordServlet extends AuthServletBase {

    private static final long serialVersionUID = 1L;

    static final String VIEW = "/WEB-INF/views/reset-password.jsp";
    static final String MSG_RESET_DONE = "Password aggiornata: ora puoi accedere";

    /** Costruttore di produzione: wiring lazy in init(). */
    public ResetPasswordServlet() {
        super();
    }

    /** Costruttore per iniezione (test). @pre control != null */
    ResetPasswordServlet(AuthProfileControl control) {
        super(control);
    }

    /** @post forward al form con attributo request "token" precompilato da param token (mai null) */
    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) {
        String token = req.getParameter("token");
        req.setAttribute("token", token == null ? "" : token);
        safeForward(req, resp, VIEW);
    }

    /**
     * @pre parametri token, password, confirmPassword
     * @post successo: redirect a /login con flash success; errore: forward al form con messaggio
     */
    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) {
        String password = readMatchingPassword(req, resp, VIEW);
        if (password == null) {
            return;
        }
        handleAuthFormPost(req, resp, VIEW, MSG_RESET_DONE,
                () -> control.resetPassword(req.getParameter("token"), password));
    }
}
