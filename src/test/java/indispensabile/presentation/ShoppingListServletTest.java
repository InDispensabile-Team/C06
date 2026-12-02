package indispensabile.presentation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.doThrow;

import indispensabile.logic.ShoppingListControl;
import indispensabile.logic.exception.DataAccessException;
import indispensabile.logic.exception.ValidationException;
import indispensabile.model.ShoppingList;
import indispensabile.model.ShoppingListItem;
import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Test unitari di {@link ShoppingListServlet} con Mockito (control e oggetti Servlet mockati).
 *
 * <p>Category Partition:
 * <ul>
 *   <li>Sessione: assente (getSession(false) == null) | presente senza userId | presente con userId Integer.</li>
 *   <li>Metodo HTTP: GET | POST.</li>
 *   <li>Parametro "userId" in request: assente | presente (deve essere ignorato).</li>
 *   <li>Azione POST: add | remove | checkout | sconosciuta | null.</li>
 *   <li>Esito Control: successo | ValidationException | DataAccessException.</li>
 * </ul>
 * Vincoli: sessione assente o senza userId implica redirect a login e control mai invocato.
 */
class ShoppingListServletTest {

    private static final String CTX = "/app";
    private static final int SESSION_USER = 7;
    private static final String DB_MSG = "Errore di aggiornamento dispensa: riprovare";

    private ShoppingListControl control;
    private HttpServletRequest req;
    private HttpServletResponse resp;
    private HttpSession session;
    private ShoppingListServlet servlet;

    @BeforeEach
    void setUp() {
        control = mock(ShoppingListControl.class);
        req = mock(HttpServletRequest.class);
        resp = mock(HttpServletResponse.class);
        session = mock(HttpSession.class);
        when(req.getContextPath()).thenReturn(CTX);
        servlet = new ShoppingListServlet(control);
    }

    private void authenticated() {
        when(req.getSession(false)).thenReturn(session);
        when(session.getAttribute(AuthFilter.SESSION_USER_ID)).thenReturn(SESSION_USER);
    }

    // ---- Accesso non autenticato ----

    @ParameterizedTest
    @ValueSource(strings = {"GET", "POST"})
    void noSession_redirectsToLogin_controlNeverCalled(String method) throws Exception {
        when(req.getSession(false)).thenReturn(null);
        invoke(method);
        verify(resp).sendRedirect(CTX + "/login");
        verifyNoInteractions(control);
    }

    @ParameterizedTest
    @ValueSource(strings = {"GET", "POST"})
    void sessionWithoutUserId_redirectsToLogin_controlNeverCalled(String method) throws Exception {
        when(req.getSession(false)).thenReturn(session);
        when(session.getAttribute(AuthFilter.SESSION_USER_ID)).thenReturn(null);
        invoke(method);
        verify(resp).sendRedirect(CTX + "/login");
        verifyNoInteractions(control);
    }

    @ParameterizedTest
    @ValueSource(strings = {"GET", "POST"})
    void sessionUserIdWrongType_redirectsToLogin(String method) throws Exception {
        when(req.getSession(false)).thenReturn(session);
        when(session.getAttribute(AuthFilter.SESSION_USER_ID)).thenReturn("7");
        invoke(method);
        verify(resp).sendRedirect(CTX + "/login");
        verifyNoInteractions(control);
    }

    // ---- userId solo da sessione ----

    @Test
    void get_ignoresUserIdRequestParameter() throws Exception {
        authenticated();
        when(req.getParameter("userId")).thenReturn("999");
        when(control.getActiveShoppingList(anyInt())).thenReturn(new ShoppingList());
        when(control.getActiveShoppingListItems(anyInt())).thenReturn(List.of());
        when(req.getRequestDispatcher(ShoppingListServlet.VIEW)).thenReturn(mock(RequestDispatcher.class));

        servlet.doGet(req, resp);

        verify(control).getActiveShoppingList(SESSION_USER);
        verify(control).getActiveShoppingListItems(SESSION_USER);
        verify(control, never()).getActiveShoppingList(999);
    }

    @Test
    void postAdd_ignoresUserIdRequestParameter() throws Exception {
        authenticated();
        when(req.getParameter("userId")).thenReturn("999");
        when(req.getParameter("action")).thenReturn("add");
        when(req.getParameter("productName")).thenReturn("dummy-product");
        when(req.getParameter("quantity")).thenReturn("2,5");

        servlet.doPost(req, resp);

        verify(control).addItem(SESSION_USER, "dummy-product", 2.5);
        verify(control, never()).addItem(eq999(), anyString(), anyDouble());
        verify(session).setAttribute(ShoppingListServlet.ATTR_FLASH_SUCCESS, "Prodotto aggiunto alla lista");
        verify(resp).sendRedirect(CTX + "/shopping-list");
    }

    private static int eq999() {
        return org.mockito.ArgumentMatchers.eq(999);
    }

    @Test
    void postRemove_usesSessionUser() throws Exception {
        authenticated();
        when(req.getParameter("userId")).thenReturn("999");
        when(req.getParameter("action")).thenReturn("remove");
        when(req.getParameter("itemId")).thenReturn("3");

        servlet.doPost(req, resp);

        verify(control).removeItem(SESSION_USER, 3);
        verify(session).setAttribute(ShoppingListServlet.ATTR_FLASH_SUCCESS, "Prodotto rimosso dalla lista");
        verify(resp).sendRedirect(CTX + "/shopping-list");
    }

    @Test
    void postCheckout_usesSessionUser() throws Exception {
        authenticated();
        when(req.getParameter("userId")).thenReturn("999");
        when(req.getParameter("action")).thenReturn("checkout");
        when(req.getParameter("listId")).thenReturn("4");
        when(req.getParameter("totalSpent")).thenReturn("12.50");
        when(req.getParameterValues("foodId")).thenReturn(null);

        servlet.doPost(req, resp);

        verify(control).checkoutShoppingList(SESSION_USER, 4, List.of(), 12.5);
        verify(session).setAttribute(ShoppingListServlet.ATTR_FLASH_SUCCESS,
                ShoppingListControl.CHECKOUT_SUCCESS_MESSAGE);
        verify(resp).sendRedirect(CTX + "/shopping-list");
    }

    // ---- Mapping eccezioni ----

    @Test
    void post_validationException_flashesMessage() throws Exception {
        authenticated();
        when(req.getParameter("action")).thenReturn("add");
        when(req.getParameter("productName")).thenReturn("");
        when(req.getParameter("quantity")).thenReturn("1");
        doThrow(new ValidationException("dummy-validation")).when(control).addItem(anyInt(), any(String.class), anyDouble());

        servlet.doPost(req, resp);

        verify(session).setAttribute(ShoppingListServlet.ATTR_FLASH_ERROR, "dummy-validation");
        verify(resp).sendRedirect(CTX + "/shopping-list");
    }

    @Test
    void post_dataAccessException_flashesDbMessage() throws Exception {
        authenticated();
        when(req.getParameter("action")).thenReturn("remove");
        when(req.getParameter("itemId")).thenReturn("1");
        doThrow(new DataAccessException("dummy-internal-detail")).when(control).removeItem(anyInt(), anyInt());

        servlet.doPost(req, resp);

        verify(session).setAttribute(ShoppingListServlet.ATTR_FLASH_ERROR, DB_MSG);
        verify(resp).sendRedirect(CTX + "/shopping-list");
    }

    @Test
    void post_nonNumericItemId_flashesValidationError() throws Exception {
        authenticated();
        when(req.getParameter("action")).thenReturn("remove");
        when(req.getParameter("itemId")).thenReturn("abc");

        servlet.doPost(req, resp);

        verify(session).setAttribute(ShoppingListServlet.ATTR_FLASH_ERROR, "Valore numerico non valido");
        verifyNoInteractions(control);
    }

    @Test
    void get_dataAccessException_setsDbMessageAndForwards() throws Exception {
        authenticated();
        RequestDispatcher rd = mock(RequestDispatcher.class);
        when(req.getRequestDispatcher(ShoppingListServlet.VIEW)).thenReturn(rd);
        when(control.getActiveShoppingList(SESSION_USER)).thenThrow(new DataAccessException("dummy"));

        servlet.doGet(req, resp);

        verify(req).setAttribute(ShoppingListServlet.ATTR_FLASH_ERROR, DB_MSG);
        verify(rd).forward(req, resp);
    }

    @Test
    void get_validationException_setsMessageAndForwards() throws Exception {
        authenticated();
        RequestDispatcher rd = mock(RequestDispatcher.class);
        when(req.getRequestDispatcher(ShoppingListServlet.VIEW)).thenReturn(rd);
        when(control.getActiveShoppingList(SESSION_USER)).thenThrow(new ValidationException("dummy-validation"));

        servlet.doGet(req, resp);

        verify(req).setAttribute(ShoppingListServlet.ATTR_FLASH_ERROR, "dummy-validation");
        verify(rd).forward(req, resp);
    }

    // ---- Azione sconosciuta ----

    @ParameterizedTest
    @ValueSource(strings = {"unknown", "ADD", ""})
    void post_unknownAction_flashesInvalidAction(String action) throws Exception {
        authenticated();
        when(req.getParameter("action")).thenReturn(action);

        servlet.doPost(req, resp);

        verify(session).setAttribute(ShoppingListServlet.ATTR_FLASH_ERROR, "Azione non valida");
        verify(resp).sendRedirect(CTX + "/shopping-list");
        verifyNoInteractions(control);
    }

    @Test
    void post_nullAction_flashesInvalidAction() throws Exception {
        authenticated();
        when(req.getParameter("action")).thenReturn(null);

        servlet.doPost(req, resp);

        verify(session).setAttribute(ShoppingListServlet.ATTR_FLASH_ERROR, "Azione non valida");
        verify(resp).sendRedirect(CTX + "/shopping-list");
    }

    // ---- GET successo ----

    @Test
    void get_success_forwardsToViewWithAttributes() throws Exception {
        authenticated();
        ShoppingList list = new ShoppingList();
        List<ShoppingListItem> items = List.of(new ShoppingListItem());
        RequestDispatcher rd = mock(RequestDispatcher.class);
        when(req.getRequestDispatcher("/WEB-INF/views/shopping-list.jsp")).thenReturn(rd);
        when(control.getActiveShoppingList(SESSION_USER)).thenReturn(list);
        when(control.getActiveShoppingListItems(SESSION_USER)).thenReturn(items);

        servlet.doGet(req, resp);

        verify(req).setAttribute("shoppingList", list);
        verify(req).setAttribute("shoppingListItems", items);
        verify(req).setAttribute("shoppingListMessage", null);
        verify(rd).forward(req, resp);
    }

    @Test
    void get_emptyList_setsEmptyMessage() throws Exception {
        authenticated();
        RequestDispatcher rd = mock(RequestDispatcher.class);
        when(req.getRequestDispatcher(ShoppingListServlet.VIEW)).thenReturn(rd);
        when(control.getActiveShoppingList(SESSION_USER)).thenReturn(new ShoppingList());
        when(control.getActiveShoppingListItems(SESSION_USER)).thenReturn(List.of());

        servlet.doGet(req, resp);

        verify(req).setAttribute("shoppingListMessage", ShoppingListControl.EMPTY_LIST_MESSAGE);
        verify(rd).forward(req, resp);
    }

    @Test
    void get_movesFlashFromSessionToRequest() throws Exception {
        authenticated();
        when(session.getAttribute(ShoppingListServlet.ATTR_FLASH_SUCCESS)).thenReturn("dummy-flash");
        RequestDispatcher rd = mock(RequestDispatcher.class);
        when(req.getRequestDispatcher(ShoppingListServlet.VIEW)).thenReturn(rd);
        when(control.getActiveShoppingList(SESSION_USER)).thenReturn(new ShoppingList());
        when(control.getActiveShoppingListItems(SESSION_USER)).thenReturn(List.of());

        servlet.doGet(req, resp);

        verify(req).setAttribute(ShoppingListServlet.ATTR_FLASH_SUCCESS, "dummy-flash");
        verify(session).removeAttribute(ShoppingListServlet.ATTR_FLASH_SUCCESS);
        assertEquals("/WEB-INF/views/shopping-list.jsp", ShoppingListServlet.VIEW);
    }

    // ---- Gestione errori I/O negli helper safeRedirect / safeForward ----

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void redirectIOException_setsStatus500OnlyIfNotCommitted(boolean committed) throws Exception {
        when(req.getSession(false)).thenReturn(null);
        doThrow(new java.io.IOException("dummy-io")).when(resp).sendRedirect(anyString());
        when(resp.isCommitted()).thenReturn(committed);

        servlet.doGet(req, resp);

        verifyStatus500(committed);
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void forwardException_setsStatus500OnlyIfNotCommitted(boolean committed) throws Exception {
        authenticated();
        RequestDispatcher rd = mock(RequestDispatcher.class);
        when(req.getRequestDispatcher(ShoppingListServlet.VIEW)).thenReturn(rd);
        when(control.getActiveShoppingList(SESSION_USER)).thenReturn(new ShoppingList());
        when(control.getActiveShoppingListItems(SESSION_USER)).thenReturn(List.of());
        doThrow(committed ? new java.io.IOException("dummy-io") : new jakarta.servlet.ServletException("dummy-servlet"))
                .when(rd).forward(req, resp);
        when(resp.isCommitted()).thenReturn(committed);

        servlet.doGet(req, resp);

        verifyStatus500(committed);
    }

    @Test
    void postRedirectIOException_isHandled() throws Exception {
        authenticated();
        when(req.getParameter("action")).thenReturn("unknown");
        doThrow(new java.io.IOException("dummy-io")).when(resp).sendRedirect(CTX + "/shopping-list");

        servlet.doPost(req, resp);

        verify(resp).setStatus(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
    }

    private void verifyStatus500(boolean committed) {
        if (committed) {
            verify(resp, never()).setStatus(anyInt());
        } else {
            verify(resp).setStatus(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
        }
    }

    private void invoke(String method) throws Exception {
        if ("GET".equals(method)) {
            servlet.doGet(req, resp);
        } else {
            servlet.doPost(req, resp);
        }
    }
}
