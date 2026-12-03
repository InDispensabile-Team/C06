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

/** Servlet /reset-password (RF_GPR_06). Parametri: token, password, confirmPassword. */
@WebServlet("/reset-password")
public class ResetPasswordServlet extends AuthServletBase {

    private static final long serialVersionUID = 1L;

    static final String VIEW = "/WEB-INF/views/reset-password.jsp";
    static final String MSG_PASSWORD_MISMATCH = "Le password non coincidono";
    static final String MSG_RESET_DONE = "Password aggiornata: ora puoi accedere";

    /** Costruttore di produzione: wiring lazy in init(). */
    public ResetPasswordServlet() {
        super();
    }

    /** Costruttore per iniezione (test). @pre control != null */
    ResetPasswordServlet(AuthProfileControl control) {
        super(control);
    }

    /** @post forward al form (il token e' letto dalla JSP da param.token) */
    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) {
        safeForward(req, resp, VIEW);
    }

    /**
     * @pre parametri token, password, confirmPassword
     * @post successo: redirect a /login con flash success; errore: forward al form con messaggio
     */
    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) {
        try {
            String password = req.getParameter("password");
            if (password == null || !password.equals(req.getParameter("confirmPassword"))) {
                throw new ValidationException(MSG_PASSWORD_MISMATCH);
            }
            control.resetPassword(req.getParameter("token"), password);
            req.getSession(true).setAttribute(ATTR_SUCCESS, MSG_RESET_DONE);
            safeRedirect(resp, req.getContextPath() + AuthFilter.LOGIN_PATH);
        } catch (ValidationException e) {
            forwardWithError(req, resp, VIEW, e.getMessage());
        } catch (DataAccessException e) {
            forwardWithError(req, resp, VIEW, DB_ERROR_MESSAGE);
        } catch (UnsupportedOperationException e) {
            forwardWithError(req, resp, VIEW, UNAVAILABLE_MESSAGE); // TODO Onda 1: findUserByResetToken
        }
    }
}
