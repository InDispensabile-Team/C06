package indispensabile.presentation;

import indispensabile.logic.exception.ValidationException;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.io.IOException;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Helper condivisi dalle Servlet (java:S1989: nessuna eccezione checked propagata da doGet/doPost).
 * Nessuna logica di dominio: solo sessione, redirect/forward, flash message e parsing numerico.
 */
final class ServletSupport {

    static final String DB_ERROR_MESSAGE = "Errore di aggiornamento dispensa: riprovare";
    static final String INVALID_NUMBER_MESSAGE = "Valore numerico non valido";

    private static final Logger LOGGER = Logger.getLogger(ServletSupport.class.getName());

    private ServletSupport() {
    }

    /**
     * Legge un Controller condiviso dal ServletContext.
     *
     * @return l'istanza, o null se la Servlet non e' inizializzata o l'attributo e' assente/di altro tipo
     */
    static <T> T fromContext(jakarta.servlet.GenericServlet servlet, String attr, Class<T> type) {
        if (servlet.getServletConfig() == null) {
            return null;
        }
        Object value = servlet.getServletContext().getAttribute(attr);
        return type.isInstance(value) ? type.cast(value) : null;
    }

    /** @return lo userId della sessione corrente, o null se assente/non valido (mai dai parametri HTTP). */
    static Integer sessionUserId(HttpServletRequest req) {
        HttpSession session = req.getSession(false);
        if (session == null) {
            return null;
        }
        Object v = session.getAttribute(AuthFilter.SESSION_USER_ID);
        return v instanceof Integer ? (Integer) v : null;
    }

    static void safeRedirect(HttpServletResponse resp, String location) {
        try {
            resp.sendRedirect(location);
        } catch (IOException e) {
            LOGGER.log(Level.SEVERE, "Redirect fallito: {0}", e.getClass().getSimpleName());
            markServerError(resp);
        }
    }

    static void safeForward(HttpServletRequest req, HttpServletResponse resp, String view) {
        try {
            req.getRequestDispatcher(view).forward(req, resp);
        } catch (IOException | ServletException e) {
            LOGGER.log(Level.SEVERE, "Forward fallito: {0}", e.getClass().getSimpleName());
            markServerError(resp);
        }
    }

    /** Imposta l'attributo request "error" e fa forward alla view (re-render del form con messaggio). */
    static void forwardWithError(HttpServletRequest req, HttpServletResponse resp, String view, String message) {
        req.setAttribute(AuthServletBase.ATTR_ERROR, message);
        safeForward(req, resp, view);
    }

    private static void markServerError(HttpServletResponse resp) {
        if (!resp.isCommitted()) {
            resp.setStatus(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
        }
    }

    /** Sposta gli attributi flash indicati dalla sessione alla request (una sola lettura). */
    static void moveFlashToRequest(HttpServletRequest req, String... names) {
        HttpSession session = req.getSession(false);
        if (session == null) {
            return;
        }
        for (String name : names) {
            Object v = session.getAttribute(name);
            if (v != null) {
                req.setAttribute(name, v);
                session.removeAttribute(name);
            }
        }
    }

    /** @throws ValidationException con {@code message} se s non e' un intero valido */
    static int parseInt(String s, String message) {
        try {
            return Integer.parseInt(s == null ? "" : s.trim());
        } catch (NumberFormatException e) {
            throw new ValidationException(message);
        }
    }

    /** Accetta la virgola come separatore decimale. @throws ValidationException se non numerico */
    static double parseDouble(String s, String message) {
        try {
            return Double.parseDouble(s == null ? "" : s.trim().replace(',', '.'));
        } catch (NumberFormatException e) {
            throw new ValidationException(message);
        }
    }
}
