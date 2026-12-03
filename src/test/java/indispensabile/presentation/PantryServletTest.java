package indispensabile.presentation;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import indispensabile.logic.PantryControl;
import indispensabile.logic.exception.DataAccessException;
import indispensabile.logic.exception.ValidationException;
import indispensabile.model.PantryItem;
import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.io.IOException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;

/**
 * Test unitari di {@link PantryServlet} con Mockito (PantryControl e oggetti Servlet mockati).
 *
 * <p>Category Partition:
 * <ul>
 *   <li>Sessione: assente | presente senza userId | userId di tipo errato | userId Integer valido.</li>
 *   <li>Metodo HTTP: GET | POST.</li>
 *   <li>Parametro "userId" in request: assente | presente (deve essere ignorato).</li>
 *   <li>Azione POST: add | updateQuantity | update | delete | sconosciuta | null.</li>
 *   <li>Parametri numerici/data: validi | virgola decimale | non numerici | null | data malformata | quantita
 *       negativa (update).</li>
 *   <li>Esito Control: successo | ValidationException | DataAccessException.</li>
 *   <li>Helper I/O: IOException | ServletException; risposta committed | non committed.</li>
 * </ul>
 * Vincoli: sessione non valida implica redirect a /login e control mai invocato; parsing invalido
 * implica messaggio "Dati inseriti invalidi, riprovare" e control mai invocato.
 */
class PantryServletTest {

    private static final String CTX = "/app";
    private static final int SESSION_USER = 7;
    private static final String DB_MSG = "Errore di aggiornamento dispensa: riprovare";
    private static final String INVALID = "Dati inseriti invalidi, riprovare";
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-01-01T10:00:00Z"), ZoneOffset.UTC);

    private PantryControl control;
    private HttpServletRequest req;
    private HttpServletResponse resp;
    private HttpSession session;
    private PantryServlet servlet;

    @BeforeEach
    void setUp() {
        control = mock(PantryControl.class);
        req = mock(HttpServletRequest.class);
        resp = mock(HttpServletResponse.class);
        session = mock(HttpSession.class);
        when(req.getContextPath()).thenReturn(CTX);
        servlet = new PantryServlet(control, CLOCK);
    }

    private void authenticated() {
        when(req.getSession(false)).thenReturn(session);
        when(session.getAttribute(AuthFilter.SESSION_USER_ID)).thenReturn(SESSION_USER);
    }

    private void action(String name) {
        authenticated();
        when(req.getParameter("action")).thenReturn(name);
    }

    private RequestDispatcher dispatcher() {
        RequestDispatcher rd = mock(RequestDispatcher.class);
        when(req.getRequestDispatcher(PantryServlet.VIEW)).thenReturn(rd);
        return rd;
    }

    // ---- Accesso non autenticato ----

    @ParameterizedTest
    @ValueSource(strings = {"GET", "POST"})
    void noSession_redirectsToLogin(String method) throws Exception {
        when(req.getSession(false)).thenReturn(null);
        invoke(method);
        verify(resp).sendRedirect(CTX + "/login");
        verifyNoInteractions(control);
    }

    @ParameterizedTest
    @ValueSource(strings = {"GET", "POST"})
    void sessionWithoutUserId_redirectsToLogin(String method) throws Exception {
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

    // ---- GET ----

    @Test
    void get_usesSessionUserAndIgnoresRequestParameter() throws Exception {
        authenticated();
        when(req.getParameter("userId")).thenReturn("999");
        RequestDispatcher rd = dispatcher();
        PantryItem expiring = new PantryItem(1.0, LocalDate.of(2026, 1, 2), SESSION_USER, 1);
        PantryItem fresh = new PantryItem(1.0, LocalDate.of(2026, 1, 20), SESSION_USER, 2);
        when(control.getAvailableStock(SESSION_USER)).thenReturn(List.of(expiring, fresh));

        servlet.doGet(req, resp);

        verify(control).getAvailableStock(SESSION_USER);
        verify(control, never()).getAvailableStock(999);
        verify(req).setAttribute("pantryItems", List.of(expiring, fresh));
        verify(req).setAttribute("expiringItems", List.of(expiring));
        verify(rd).forward(req, resp);
    }

    @Test
    void get_dataAccessException_setsDbMessageAndForwards() throws Exception {
        authenticated();
        RequestDispatcher rd = dispatcher();
        when(control.getAvailableStock(SESSION_USER)).thenThrow(new DataAccessException("dummy"));

        servlet.doGet(req, resp);

        verify(req).setAttribute(PantryServlet.ATTR_FLASH_ERROR, DB_MSG);
        verify(rd).forward(req, resp);
    }

    @Test
    void get_validationException_setsMessageAndForwards() throws Exception {
        authenticated();
        RequestDispatcher rd = dispatcher();
        when(control.getAvailableStock(SESSION_USER)).thenThrow(new ValidationException("dummy-validation"));

        servlet.doGet(req, resp);

        verify(req).setAttribute(PantryServlet.ATTR_FLASH_ERROR, "dummy-validation");
        verify(rd).forward(req, resp);
    }

    @Test
    void get_movesFlashFromSessionToRequest() throws Exception {
        authenticated();
        when(session.getAttribute(PantryServlet.ATTR_FLASH_SUCCESS)).thenReturn("dummy-ok");
        when(session.getAttribute(PantryServlet.ATTR_FLASH_ERROR)).thenReturn("dummy-err");
        dispatcher();
        when(control.getAvailableStock(SESSION_USER)).thenReturn(List.of());

        servlet.doGet(req, resp);

        verify(req).setAttribute(PantryServlet.ATTR_FLASH_SUCCESS, "dummy-ok");
        verify(req).setAttribute(PantryServlet.ATTR_FLASH_ERROR, "dummy-err");
        verify(session).removeAttribute(PantryServlet.ATTR_FLASH_SUCCESS);
        verify(session).removeAttribute(PantryServlet.ATTR_FLASH_ERROR);
        assertEquals("/WEB-INF/views/pantry.jsp", PantryServlet.VIEW);
    }

    // ---- POST add ----

    @Test
    void postAdd_usesSessionUser_andFlashesSuccess() throws Exception {
        action("add");
        when(req.getParameter("userId")).thenReturn("999");
        when(req.getParameter("foodName")).thenReturn("dummy-food");
        when(req.getParameter("quantity")).thenReturn("2,5");
        when(req.getParameter("expirationDate")).thenReturn("2026-02-03");

        servlet.doPost(req, resp);

        verify(control).addPantryItem(SESSION_USER, "dummy-food", 2.5, LocalDate.of(2026, 2, 3));
        verify(control, never()).addPantryItem(eq(999), anyString(), org.mockito.ArgumentMatchers.anyDouble(), any());
        verify(session).setAttribute(PantryServlet.ATTR_FLASH_SUCCESS, "Alimento aggiunto alla dispensa");
        verify(resp).sendRedirect(CTX + "/pantry");
    }

    @ParameterizedTest
    @CsvSource(value = {"abc,2026-02-03", "1,not-a-date", "1,", "'',2026-02-03"})
    void postAdd_unparsableInput_flashesInvalidAndSkipsControl(String qty, String date) throws Exception {
        action("add");
        when(req.getParameter("foodName")).thenReturn("dummy-food");
        when(req.getParameter("quantity")).thenReturn(qty);
        when(req.getParameter("expirationDate")).thenReturn(date);

        servlet.doPost(req, resp);

        verify(session).setAttribute(PantryServlet.ATTR_FLASH_ERROR, INVALID);
        verifyNoInteractions(control);
        verify(resp).sendRedirect(CTX + "/pantry");
    }

    @Test
    void postAdd_nullParameters_flashesInvalid() throws Exception {
        action("add");
        servlet.doPost(req, resp);
        verify(session).setAttribute(PantryServlet.ATTR_FLASH_ERROR, INVALID);
        verifyNoInteractions(control);
    }

    // ---- POST updateQuantity ----

    @Test
    void postUpdateQuantity_usesSessionUser() throws Exception {
        action("updateQuantity");
        when(req.getParameter("userId")).thenReturn("999");
        when(req.getParameter("itemId")).thenReturn("3");
        when(req.getParameter("quantity")).thenReturn("0");

        servlet.doPost(req, resp);

        verify(control).updateItemQuantity(SESSION_USER, 3, 0.0);
        verify(session).setAttribute(PantryServlet.ATTR_FLASH_SUCCESS, "Quantita' aggiornata");
        verify(resp).sendRedirect(CTX + "/pantry");
    }

    @Test
    void postUpdateQuantity_nonNumericItemId_flashesInvalid() throws Exception {
        action("updateQuantity");
        when(req.getParameter("itemId")).thenReturn("x");
        when(req.getParameter("quantity")).thenReturn("1");

        servlet.doPost(req, resp);

        verify(session).setAttribute(PantryServlet.ATTR_FLASH_ERROR, INVALID);
        verifyNoInteractions(control);
    }

    // ---- POST update ----

    @Test
    void postUpdate_buildsItemAndUsesSessionUser() throws Exception {
        action("update");
        when(req.getParameter("itemId")).thenReturn("4");
        when(req.getParameter("quantity")).thenReturn("1.5");
        when(req.getParameter("expirationDate")).thenReturn("2026-03-04");

        servlet.doPost(req, resp);

        ArgumentCaptor<PantryItem> cap = ArgumentCaptor.forClass(PantryItem.class);
        verify(control).updatePantryItem(eq(SESSION_USER), cap.capture());
        assertEquals(4, cap.getValue().getId());
        assertEquals(1.5, cap.getValue().getQuantity());
        assertEquals(LocalDate.of(2026, 3, 4), cap.getValue().getExpirationDate());
        verify(session).setAttribute(PantryServlet.ATTR_FLASH_SUCCESS, "Alimento aggiornato");
    }

    @ParameterizedTest
    @CsvSource({"-1,2026-03-04", "NaN,2026-03-04", "Infinity,2026-03-04", "1,bad-date"})
    void postUpdate_invalidQuantityOrDate_flashesInvalid(String qty, String date) throws Exception {
        action("update");
        when(req.getParameter("itemId")).thenReturn("4");
        when(req.getParameter("quantity")).thenReturn(qty);
        when(req.getParameter("expirationDate")).thenReturn(date);

        servlet.doPost(req, resp);

        verify(session).setAttribute(PantryServlet.ATTR_FLASH_ERROR, INVALID);
        verifyNoInteractions(control);
    }

    // ---- POST delete ----

    @Test
    void postDelete_usesSessionUser() throws Exception {
        action("delete");
        when(req.getParameter("userId")).thenReturn("999");
        when(req.getParameter("itemId")).thenReturn("3");

        servlet.doPost(req, resp);

        verify(control).deletePantryItem(SESSION_USER, 3);
        verify(session).setAttribute(PantryServlet.ATTR_FLASH_SUCCESS, "Alimento eliminato dalla dispensa");
        verify(resp).sendRedirect(CTX + "/pantry");
    }

    // ---- Mapping eccezioni ----

    @Test
    void post_validationException_flashesMessage() throws Exception {
        action("delete");
        when(req.getParameter("itemId")).thenReturn("1");
        doThrow(new ValidationException("dummy-validation")).when(control).deletePantryItem(anyInt(), anyInt());

        servlet.doPost(req, resp);

        verify(session).setAttribute(PantryServlet.ATTR_FLASH_ERROR, "dummy-validation");
        verify(resp).sendRedirect(CTX + "/pantry");
    }

    @Test
    void post_dataAccessException_flashesDbMessage() throws Exception {
        action("delete");
        when(req.getParameter("itemId")).thenReturn("1");
        doThrow(new DataAccessException("dummy-internal-detail")).when(control).deletePantryItem(anyInt(), anyInt());

        servlet.doPost(req, resp);

        verify(session).setAttribute(PantryServlet.ATTR_FLASH_ERROR, DB_MSG);
        verify(resp).sendRedirect(CTX + "/pantry");
    }

    @ParameterizedTest
    @ValueSource(strings = {"unknown", "ADD", ""})
    void post_unknownAction_flashesInvalidAction(String act) throws Exception {
        action(act);
        servlet.doPost(req, resp);
        verify(session).setAttribute(PantryServlet.ATTR_FLASH_ERROR, "Azione non valida");
        verify(resp).sendRedirect(CTX + "/pantry");
        verifyNoInteractions(control);
    }

    @Test
    void post_nullAction_flashesInvalidAction() throws Exception {
        action(null);
        servlet.doPost(req, resp);
        verify(session).setAttribute(PantryServlet.ATTR_FLASH_ERROR, "Azione non valida");
        verifyNoInteractions(control);
    }

    // ---- init ----

    @Test
    void init_withInjectedDependencies_keepsThem() throws Exception {
        servlet.init();
        authenticated();
        dispatcher();
        when(control.getAvailableStock(SESSION_USER)).thenReturn(List.of());
        servlet.doGet(req, resp);
        verify(control).getAvailableStock(SESSION_USER);
    }

    @Test
    void init_productionConstructor_buildsDefaults() {
        assertDoesNotThrow(() -> new PantryServlet().init());
    }


    // ---- Helper I/O ----

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void redirectIOException_setsStatus500OnlyIfNotCommitted(boolean committed) throws Exception {
        when(req.getSession(false)).thenReturn(null);
        doThrow(new IOException("dummy-io")).when(resp).sendRedirect(anyString());
        when(resp.isCommitted()).thenReturn(committed);

        servlet.doGet(req, resp);

        verifyStatus500(committed);
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void forwardException_setsStatus500OnlyIfNotCommitted(boolean committed) throws Exception {
        authenticated();
        RequestDispatcher rd = dispatcher();
        when(control.getAvailableStock(SESSION_USER)).thenReturn(List.of());
        doThrow(committed ? new IOException("dummy-io") : new ServletException("dummy-servlet"))
                .when(rd).forward(req, resp);
        when(resp.isCommitted()).thenReturn(committed);

        servlet.doGet(req, resp);

        verifyStatus500(committed);
    }

    @Test
    void postRedirectIOException_isHandled() throws Exception {
        action("unknown");
        doThrow(new IOException("dummy-io")).when(resp).sendRedirect(CTX + "/pantry");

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
