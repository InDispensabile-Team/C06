package indispensabile.presentation;

import indispensabile.logic.PantryControl;
import indispensabile.logic.exception.DataAccessException;
import indispensabile.logic.exception.ValidationException;
import indispensabile.model.PantryItem;
import indispensabile.persistence.InDispensabileDAO;
import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.io.IOException;
import java.time.Clock;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Servlet /pantry (UC_GDP_*). Legge sempre lo user_id dalla sessione HTTP (mai dai parametri)
 * e delega a {@link PantryControl}. Azioni POST: add, updateQuantity, update, delete.
 */
@WebServlet("/pantry")
public class PantryServlet extends HttpServlet {

    private static final long serialVersionUID = 1L;

    static final String VIEW = "/WEB-INF/views/pantry.jsp";
    static final String ATTR_FLASH_SUCCESS = "pantrySuccess";
    static final String ATTR_FLASH_ERROR = "pantryError";
    static final String DB_ERROR_MESSAGE = "Errore di aggiornamento dispensa: riprovare";

    private static final Logger LOGGER = Logger.getLogger(PantryServlet.class.getName());

    private transient PantryControl control;
    private transient Clock clock;

    /** Costruttore di produzione: wiring lazy in init(). */
    public PantryServlet() {
        // inizializzazione lazy in init()
    }

    /**
     * Costruttore per iniezione (test).
     *
     * @pre control != null e clock != null
     */
    PantryServlet(PantryControl control, Clock clock) {
        this.control = control;
        this.clock = clock;
    }

    @Override
    public void init() throws ServletException {
        if (clock == null) {
            clock = Clock.systemDefaultZone();
        }
        if (control == null) {
            control = new PantryControl(new InDispensabileDAO(), clock);
        }
    }

    /**
     * Mostra la dispensa (una sola query: la lista in scadenza e' derivata dalla giacenza).
     *
     * @pre sessione autenticata con attributo userId
     * @post forward alla view con attributi pantryItems e expiringItems
     */
    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) {
        Integer userId = sessionUserId(req);
        if (userId == null) {
            safeRedirect(resp, req.getContextPath() + AuthFilter.LOGIN_PATH);
            return;
        }
        moveFlashToRequest(req);
        try {
            List<PantryItem> items = control.getAvailableStock(userId);
            List<PantryItem> expiring = new ArrayList<>();
            for (PantryItem p : items) {
                if (p.isExpiringWithin24Hours(clock)) {
                    expiring.add(p);
                }
            }
            req.setAttribute("pantryItems", items);
            req.setAttribute("expiringItems", expiring);
        } catch (DataAccessException e) {
            req.setAttribute(ATTR_FLASH_ERROR, DB_ERROR_MESSAGE);
        } catch (ValidationException e) {
            req.setAttribute(ATTR_FLASH_ERROR, e.getMessage());
        }
        safeForward(req, resp, VIEW);
    }

    /**
     * Esegue add / updateQuantity / update / delete e redirect (PRG) a /pantry con messaggio in sessione.
     *
     * @pre sessione autenticata con attributo userId
     * @post azione eseguita o messaggio di errore memorizzato; redirect a /pantry
     */
    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) {
        Integer userId = sessionUserId(req);
        if (userId == null) {
            safeRedirect(resp, req.getContextPath() + AuthFilter.LOGIN_PATH);
            return;
        }
        HttpSession session = req.getSession(false);
        String action = req.getParameter("action");
        try {
            if ("add".equals(action)) {
                control.addPantryItem(userId, req.getParameter("foodName"),
                        parseDouble(req.getParameter("quantity")), parseDate(req.getParameter("expirationDate")));
                session.setAttribute(ATTR_FLASH_SUCCESS, "Alimento aggiunto alla dispensa");
            } else if ("updateQuantity".equals(action)) {
                control.updateItemQuantity(userId, parseInt(req.getParameter("itemId")),
                        parseDouble(req.getParameter("quantity")));
                session.setAttribute(ATTR_FLASH_SUCCESS, "Quantita' aggiornata");
            } else if ("update".equals(action)) {
                PantryItem item = new PantryItem();
                item.setId(parseInt(req.getParameter("itemId")));
                item.setQuantity(parseNonNegative(req.getParameter("quantity")));
                item.setExpirationDate(parseDate(req.getParameter("expirationDate")));
                control.updatePantryItem(userId, item);
                session.setAttribute(ATTR_FLASH_SUCCESS, "Alimento aggiornato");
            } else if ("delete".equals(action)) {
                control.deletePantryItem(userId, parseInt(req.getParameter("itemId")));
                session.setAttribute(ATTR_FLASH_SUCCESS, "Alimento eliminato dalla dispensa");
            } else {
                session.setAttribute(ATTR_FLASH_ERROR, "Azione non valida");
            }
        } catch (ValidationException e) {
            session.setAttribute(ATTR_FLASH_ERROR, e.getMessage());
        } catch (DataAccessException e) {
            session.setAttribute(ATTR_FLASH_ERROR, DB_ERROR_MESSAGE);
        }
        safeRedirect(resp, req.getContextPath() + "/pantry");
    }

    private static void safeRedirect(HttpServletResponse resp, String location) {
        try {
            resp.sendRedirect(location);
        } catch (IOException e) {
            LOGGER.log(Level.SEVERE, "Redirect fallito: {0}", e.getClass().getSimpleName());
            markServerError(resp);
        }
    }

    private static void safeForward(HttpServletRequest req, HttpServletResponse resp, String view) {
        try {
            req.getRequestDispatcher(view).forward(req, resp);
        } catch (IOException | ServletException e) {
            LOGGER.log(Level.SEVERE, "Forward fallito: {0}", e.getClass().getSimpleName());
            markServerError(resp);
        }
    }

    private static void markServerError(HttpServletResponse resp) {
        if (!resp.isCommitted()) {
            resp.setStatus(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
        }
    }

    private static Integer sessionUserId(HttpServletRequest req) {
        HttpSession session = req.getSession(false);
        if (session == null) {
            return null;
        }
        Object v = session.getAttribute(AuthFilter.SESSION_USER_ID);
        return v instanceof Integer ? (Integer) v : null;
    }

    private static void moveFlashToRequest(HttpServletRequest req) {
        HttpSession session = req.getSession(false);
        if (session == null) {
            return;
        }
        for (String name : new String[] {ATTR_FLASH_SUCCESS, ATTR_FLASH_ERROR}) {
            Object v = session.getAttribute(name);
            if (v != null) {
                req.setAttribute(name, v);
                session.removeAttribute(name);
            }
        }
    }

    private static LocalDate parseDate(String s) {
        try {
            return LocalDate.parse(s == null ? "" : s.trim());
        } catch (DateTimeParseException e) {
            throw new ValidationException(PantryControl.INVALID_DATA_MESSAGE);
        }
    }

    private static int parseInt(String s) {
        try {
            return Integer.parseInt(s == null ? "" : s.trim());
        } catch (NumberFormatException e) {
            throw new ValidationException(PantryControl.INVALID_DATA_MESSAGE);
        }
    }

    private static double parseDouble(String s) {
        try {
            return Double.parseDouble(s == null ? "" : s.trim().replace(',', '.'));
        } catch (NumberFormatException e) {
            throw new ValidationException(PantryControl.INVALID_DATA_MESSAGE);
        }
    }

    /** Come parseDouble ma rifiuta valori negativi/non finiti (il model PantryItem lancia IllegalArgumentException). */
    private static double parseNonNegative(String s) {
        double v = parseDouble(s);
        if (Double.isNaN(v) || Double.isInfinite(v) || v < 0) {
            throw new ValidationException(PantryControl.INVALID_DATA_MESSAGE);
        }
        return v;
    }
}
