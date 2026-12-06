package indispensabile.presentation;

import static indispensabile.presentation.ServletSupport.safeForward;

import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Servlet /error (rotta pubblica): destinazione delle {@code <error-page>} di web.xml.
 * Espone solo un messaggio generico (mai stack trace ne' dettagli dell'eccezione).
 */
@WebServlet("/error")
public class ErrorServlet extends HttpServlet {

    private static final long serialVersionUID = 1L;

    static final String VIEW = "/WEB-INF/views/error.jsp";
    static final String MSG_NOT_FOUND = "Pagina non trovata";
    static final String MSG_GENERIC = "Si e' verificato un errore: riprovare piu' tardi";

    /**
     * @pre nessuna
     * @post status HTTP impostato da jakarta.servlet.error.status_code (se presente);
     *       forward a error.jsp con attributo "error" generico
     */
    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) {
        handle(req, resp);
    }

    /** Stessa gestione di {@link #doGet}. */
    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) {
        handle(req, resp);
    }

    private static void handle(HttpServletRequest req, HttpServletResponse resp) {
        Object code = req.getAttribute(RequestDispatcher.ERROR_STATUS_CODE);
        int status = code instanceof Integer ? (Integer) code : 0;
        if (status >= 400 && status < 600) {
            resp.setStatus(status);
        }
        req.setAttribute(AuthServletBase.ATTR_ERROR,
                status == HttpServletResponse.SC_NOT_FOUND ? MSG_NOT_FOUND : MSG_GENERIC);
        safeForward(req, resp, VIEW);
    }
}
