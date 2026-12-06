package indispensabile.presentation;

import static indispensabile.presentation.ServletSupport.safeForward;
import static indispensabile.presentation.ServletSupport.sessionUserId;

import indispensabile.logic.ShoppingListControl;
import indispensabile.logic.exception.DataAccessException;
import indispensabile.logic.exception.ValidationException;
import indispensabile.persistence.InDispensabileDAO;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.time.Clock;

/**
 * Servlet /home: pagina iniziale dell'utente autenticato. La rotta e' protetta da {@link AuthFilter}
 * (un Guest viene reindirizzato a /login); lo user_id e' letto solo dalla sessione.
 * Espone il numero di voci ancora da acquistare nella lista della spesa attiva.
 */
@WebServlet("/home")
public class HomeServlet extends HttpServlet {

    private static final long serialVersionUID = 1L;

    static final String VIEW = "/WEB-INF/views/home.jsp";
    static final String ATTR_SHOPPING_COUNT = "shoppingCount";
    static final String ATTR_HOME_ERROR = "homeError";
    static final String HOME_ERROR_MESSAGE = "Impossibile aggiornare il riepilogo della lista della spesa";

    private transient ShoppingListControl shoppingControl;

    /** Costruttore di produzione: wiring lazy in init(). */
    public HomeServlet() {
        // inizializzazione lazy in init()
    }

    /**
     * Costruttore per iniezione (test).
     *
     * @pre shoppingControl != null
     */
    HomeServlet(ShoppingListControl shoppingControl) {
        this.shoppingControl = shoppingControl;
    }

    @Override
    public void init() {
        if (shoppingControl == null) {
            shoppingControl = ServletSupport.fromContext(this, AppContextListener.ATTR_SHOPPING_LIST_CONTROL,
                    ShoppingListControl.class);
        }
        if (shoppingControl == null) {
            shoppingControl = new ShoppingListControl(new InDispensabileDAO(), Clock.systemDefaultZone());
        }
    }

    /**
     * @pre sessione autenticata (garantita da AuthFilter)
     * @post forward a home.jsp con attributo shoppingCount = voci non ancora acquistate della lista ACTIVE
     */
    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) {
        Integer userId = sessionUserId(req);
        if (userId != null && shoppingControl != null) {
            try {
                long toBuy = shoppingControl.getActiveShoppingListItems(userId).stream()
                        .filter(item -> !item.isBought()).count();
                req.setAttribute(ATTR_SHOPPING_COUNT, toBuy);
            } catch (DataAccessException | ValidationException e) {
                req.setAttribute(ATTR_HOME_ERROR, HOME_ERROR_MESSAGE);
            }
        }
        safeForward(req, resp, VIEW);
    }
}
