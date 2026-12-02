package indispensabile.presentation;

import indispensabile.logic.CheckoutItem;
import indispensabile.logic.ShoppingListControl;
import indispensabile.logic.exception.DataAccessException;
import indispensabile.logic.exception.ValidationException;
import indispensabile.model.ShoppingList;
import indispensabile.model.ShoppingListItem;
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
 * Servlet /shopping-list (UC_GLS_04/05/06, RF_GLS_04). Legge sempre lo user_id dalla sessione HTTP
 * (mai dai parametri) e delega a {@link ShoppingListControl}. Azioni POST: add, remove, checkout.
 */
@WebServlet("/shopping-list")
public class ShoppingListServlet extends HttpServlet {

    private static final long serialVersionUID = 1L;

    static final String VIEW = "/WEB-INF/views/shopping-list.jsp";
    static final String ATTR_FLASH_SUCCESS = "shoppingListSuccess";
    static final String ATTR_FLASH_ERROR = "shoppingListError";
    static final String DB_ERROR_MESSAGE = "Errore di aggiornamento dispensa: riprovare";

    private static final Logger LOGGER = Logger.getLogger(ShoppingListServlet.class.getName());

    private transient ShoppingListControl control;

    /** Costruttore di produzione: wiring con DAO di default e orologio di sistema. */
    public ShoppingListServlet() {
        // inizializzazione lazy in init()
    }

    /**
     * Costruttore per iniezione (test).
     *
     * @pre control != null
     */
    ShoppingListServlet(ShoppingListControl control) {
        this.control = control;
    }

    @Override
    public void init() throws ServletException {
        if (control == null) {
            control = new ShoppingListControl(new InDispensabileDAO(), Clock.systemDefaultZone());
        }
    }

    /**
     * Mostra la lista attiva con voci e messaggio di lista vuota.
     *
     * @pre sessione autenticata con attributo userId
     * @post forward alla view con attributi shoppingList, shoppingListItems, shoppingListMessage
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
            ShoppingList list = control.getActiveShoppingList(userId);
            req.setAttribute("shoppingList", list);
            List<ShoppingListItem> items = control.getActiveShoppingListItems(userId);
            req.setAttribute("shoppingListItems", items);
            req.setAttribute("shoppingListMessage", items.isEmpty() ? ShoppingListControl.EMPTY_LIST_MESSAGE : null);
        } catch (DataAccessException e) {
            req.setAttribute(ATTR_FLASH_ERROR, DB_ERROR_MESSAGE);
        } catch (ValidationException e) {
            req.setAttribute(ATTR_FLASH_ERROR, e.getMessage());
        }
        safeForward(req, resp, VIEW);
    }

    /**
     * Esegue add / remove / checkout e redirect (PRG) a /shopping-list con messaggio in sessione.
     *
     * @pre sessione autenticata con attributo userId
     * @post azione eseguita o messaggio di errore memorizzato; redirect a /shopping-list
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
                control.addItem(userId, req.getParameter("productName"), parseDouble(req.getParameter("quantity")));
                session.setAttribute(ATTR_FLASH_SUCCESS, "Prodotto aggiunto alla lista");
            } else if ("remove".equals(action)) {
                control.removeItem(userId, parseInt(req.getParameter("itemId")));
                session.setAttribute(ATTR_FLASH_SUCCESS, "Prodotto rimosso dalla lista");
            } else if ("checkout".equals(action)) {
                control.checkoutShoppingList(userId, parseInt(req.getParameter("listId")),
                        parseCheckoutItems(req), parseDouble(req.getParameter("totalSpent")));
                session.setAttribute(ATTR_FLASH_SUCCESS, ShoppingListControl.CHECKOUT_SUCCESS_MESSAGE);
            } else {
                session.setAttribute(ATTR_FLASH_ERROR, "Azione non valida");
            }
        } catch (ValidationException e) {
            session.setAttribute(ATTR_FLASH_ERROR, e.getMessage());
        } catch (DataAccessException e) {
            session.setAttribute(ATTR_FLASH_ERROR, DB_ERROR_MESSAGE);
        }
        safeRedirect(resp, req.getContextPath() + "/shopping-list");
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

    private static List<CheckoutItem> parseCheckoutItems(HttpServletRequest req) {
        String[] foodIds = req.getParameterValues("foodId");
        String[] quantities = req.getParameterValues("purchasedQuantity");
        String[] dates = req.getParameterValues("expirationDate");
        List<CheckoutItem> items = new ArrayList<>();
        if (foodIds == null) {
            return items;
        }
        if (quantities == null || dates == null
                || quantities.length != foodIds.length || dates.length != foodIds.length) {
            throw new ValidationException("Dati di checkout incompleti");
        }
        for (int i = 0; i < foodIds.length; i++) {
            LocalDate date = null;
            if (dates[i] != null && !dates[i].isBlank()) {
                try {
                    date = LocalDate.parse(dates[i].trim());
                } catch (DateTimeParseException e) {
                    throw new ValidationException("Data di scadenza non valida");
                }
            }
            items.add(new CheckoutItem(parseInt(foodIds[i]), parseDouble(quantities[i]), date));
        }
        return items;
    }

    private static int parseInt(String s) {
        try {
            return Integer.parseInt(s == null ? "" : s.trim());
        } catch (NumberFormatException e) {
            throw new ValidationException("Valore numerico non valido");
        }
    }

    private static double parseDouble(String s) {
        try {
            return Double.parseDouble(s == null ? "" : s.trim().replace(',', '.'));
        } catch (NumberFormatException e) {
            throw new ValidationException("Valore numerico non valido");
        }
    }
}
