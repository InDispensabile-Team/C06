package indispensabile.presentation;

import static indispensabile.presentation.ServletSupport.safeRedirect;

import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

/** Servlet /logout: invalida la sessione (solo POST, come da header.jspf; GET non ha effetti). */
@WebServlet("/logout")
public class LogoutServlet extends HttpServlet {

    private static final long serialVersionUID = 1L;

    /** @post nessuna modifica di sessione; redirect a /home (evita logout via link/CSRF) */
    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) {
        safeRedirect(resp, req.getContextPath() + AuthServletBase.HOME_PATH);
    }

    /** @post sessione invalidata (se presente); redirect a /login */
    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) {
        HttpSession session = req.getSession(false);
        if (session != null) {
            session.invalidate();
        }
        safeRedirect(resp, req.getContextPath() + AuthFilter.LOGIN_PATH);
    }
}
