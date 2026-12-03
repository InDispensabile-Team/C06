package indispensabile.presentation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import indispensabile.logic.EconomicControl;
import indispensabile.logic.exception.DataAccessException;
import indispensabile.logic.exception.ValidationException;
import indispensabile.model.Balance;
import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.time.YearMonth;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Test unitari di {@link EconomicServlet} (EconomicControl e oggetti Servlet mockati).
 *
 * <p>Category Partition:
 * <ul>
 *   <li>Sessione: assente | userId assente | userId valido (parametro "userId" in request ignorato).</li>
 *   <li>Metodo: GET (HTML | format=json) | POST.</li>
 *   <li>Filtro: nessuno | lastMonth.</li>
 *   <li>Azione POST: addExpense | sconosciuta | null. Importo: valido | virgola | non numerico | null.</li>
 *   <li>Esito Control: successo | ValidationException | DataAccessException.</li>
 *   <li>Helper I/O: IOException | ServletException; risposta committed | non committed.</li>
 * </ul>
 */
class EconomicServletTest {

    private static final String CTX = "/app";
    private static final int USER = 7;

    private EconomicControl control;
    private HttpServletRequest req;
    private HttpServletResponse resp;
    private HttpSession session;
    private EconomicServlet servlet;

    @BeforeEach
    void setUp() {
        control = mock(EconomicControl.class);
        req = mock(HttpServletRequest.class);
        resp = mock(HttpServletResponse.class);
        session = mock(HttpSession.class);
        when(req.getContextPath()).thenReturn(CTX);
        servlet = new EconomicServlet(control);
    }

    private void authenticated() {
        when(req.getSession(false)).thenReturn(session);
        when(session.getAttribute(AuthFilter.SESSION_USER_ID)).thenReturn(USER);
    }

    private Map<YearMonth, Double> totals() {
        Map<YearMonth, Double> m = new LinkedHashMap<>();
        m.put(YearMonth.of(2026, 11), 0.0);
        m.put(YearMonth.of(2026, 12), 20.5);
        return m;
    }

    private RequestDispatcher dispatcher() {
        RequestDispatcher rd = mock(RequestDispatcher.class);
        when(req.getRequestDispatcher(EconomicServlet.VIEW)).thenReturn(rd);
        return rd;
    }

    @Test
    void initWiresControlWhenAbsent() throws ServletException {
        servlet.init();
        new EconomicServlet();
    }

    @Test
    void getWithoutSessionRedirectsToLogin() throws IOException {
        servlet.doGet(req, resp);
        verify(resp).sendRedirect(CTX + "/login");
        verifyNoInteractions(control);
    }

    @Test
    void postWithoutUserIdRedirectsToLogin() throws IOException {
        when(req.getSession(false)).thenReturn(session);
        servlet.doPost(req, resp);
        verify(resp).sendRedirect(CTX + "/login");
        verifyNoInteractions(control);
    }

    @ParameterizedTest
    @ValueSource(strings = {"all", "lastMonth"})
    void getForwardsWithChartAttributes(String filter) throws Exception {
        authenticated();
        when(req.getParameter("userId")).thenReturn("999");
        when(req.getParameter("filter")).thenReturn(filter);
        boolean last = "lastMonth".equals(filter);
        when(control.getMonthlyTotals(USER, last)).thenReturn(totals());
        Balance b = new Balance(50, USER);
        when(control.getBalance(USER)).thenReturn(b);
        when(control.calculateMonthlyAverage(USER)).thenReturn(10.25);
        RequestDispatcher rd = dispatcher();

        servlet.doGet(req, resp);

        verify(req).setAttribute("balance", b);
        verify(req).setAttribute("monthlyAverage", 10.25);
        verify(req).setAttribute("chartJson", "{\"labels\":[\"nov 2026\",\"dic 2026\"],\"totals\":[0.00,20.50]}");
        verify(req).setAttribute("filter", last ? "lastMonth" : "all");
        verify(control, never()).getMonthlyTotals(eq(999), org.mockito.ArgumentMatchers.anyBoolean());
        verify(rd).forward(req, resp);
    }

    @Test
    void getJsonWritesChartData() throws Exception {
        authenticated();
        when(req.getParameter("format")).thenReturn("json");
        when(control.getMonthlyTotals(USER, false)).thenReturn(totals());
        StringWriter sw = new StringWriter();
        when(resp.getWriter()).thenReturn(new PrintWriter(sw));

        servlet.doGet(req, resp);

        verify(resp).setStatus(HttpServletResponse.SC_OK);
        verify(resp).setContentType("application/json");
        assertEquals("{\"labels\":[\"nov 2026\",\"dic 2026\"],\"totals\":[0.00,20.50]}", sw.toString());
        verify(req, never()).getRequestDispatcher(any());
    }

    @Test
    void getJsonErrorsMapToStatus() throws Exception {
        authenticated();
        when(req.getParameter("format")).thenReturn("json");
        StringWriter sw = new StringWriter();
        when(resp.getWriter()).thenReturn(new PrintWriter(sw));
        when(control.getMonthlyTotals(USER, false)).thenThrow(new DataAccessException("x"));
        servlet.doGet(req, resp);
        verify(resp).setStatus(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
        assertTrue(sw.toString().contains("error"));

        doThrow(new ValidationException("Utente non valido")).when(control).getMonthlyTotals(USER, false);
        servlet.doGet(req, resp);
        verify(resp).setStatus(HttpServletResponse.SC_BAD_REQUEST);
    }

    @Test
    void getJsonIoFailureSetsServerError() throws Exception {
        authenticated();
        when(req.getParameter("format")).thenReturn("json");
        when(control.getMonthlyTotals(USER, false)).thenReturn(totals());
        when(resp.getWriter()).thenThrow(new IOException("boom"));
        when(resp.isCommitted()).thenReturn(false);
        servlet.doGet(req, resp);
        verify(resp).setStatus(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
    }

    @Test
    void getDataAccessErrorShowsMessageAndForwards() throws Exception {
        authenticated();
        when(control.getMonthlyTotals(USER, false)).thenThrow(new DataAccessException("x"));
        RequestDispatcher rd = dispatcher();
        servlet.doGet(req, resp);
        verify(req).setAttribute(EconomicServlet.ATTR_FLASH_ERROR, EconomicServlet.DB_ERROR_MESSAGE);
        verify(rd).forward(req, resp);
    }

    @Test
    void getValidationErrorShowsMessage() throws Exception {
        authenticated();
        when(control.getMonthlyTotals(USER, false)).thenReturn(totals());
        when(control.getBalance(USER)).thenThrow(new ValidationException("Bilancio inesistente"));
        RequestDispatcher rd = dispatcher();
        servlet.doGet(req, resp);
        verify(req).setAttribute(EconomicServlet.ATTR_FLASH_ERROR, "Bilancio inesistente");
        verify(rd).forward(req, resp);
    }

    @Test
    void getForwardFailureSetsServerErrorWhenNotCommitted() throws Exception {
        authenticated();
        when(control.getMonthlyTotals(USER, false)).thenReturn(totals());
        when(control.getBalance(USER)).thenReturn(new Balance(0, USER));
        RequestDispatcher rd = dispatcher();
        doThrow(new ServletException("boom")).when(rd).forward(req, resp);
        when(resp.isCommitted()).thenReturn(false);
        servlet.doGet(req, resp);
        verify(resp).setStatus(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
    }

    @ParameterizedTest
    @CsvSource({"20.5,20.5", "'12,30',12.30", "0,0.0"})
    void postAddExpenseRecordsManualExpense(String raw, double expected) throws Exception {
        authenticated();
        when(req.getParameter("action")).thenReturn("addExpense");
        when(req.getParameter("amount")).thenReturn(raw);
        when(req.getParameter("userId")).thenReturn("999");

        servlet.doPost(req, resp);

        verify(control).recordExpense(USER, expected, null);
        verify(session).setAttribute(EconomicServlet.ATTR_FLASH_SUCCESS, "Spesa registrata");
        verify(resp).sendRedirect(CTX + "/economic");
    }

    @ParameterizedTest
    @ValueSource(strings = {"abc", ""})
    void postInvalidAmountNeverCallsControl(String raw) throws Exception {
        authenticated();
        when(req.getParameter("action")).thenReturn("addExpense");
        when(req.getParameter("amount")).thenReturn(raw);
        servlet.doPost(req, resp);
        verify(control, never()).recordExpense(anyInt(), anyDouble(), any());
        verify(session).setAttribute(EconomicServlet.ATTR_FLASH_ERROR, EconomicControl.INVALID_DATA_MESSAGE);
    }

    @Test
    void postNullAmountIsInvalid() throws Exception {
        authenticated();
        when(req.getParameter("action")).thenReturn("addExpense");
        servlet.doPost(req, resp);
        verify(session).setAttribute(EconomicServlet.ATTR_FLASH_ERROR, EconomicControl.INVALID_DATA_MESSAGE);
    }

    @ParameterizedTest
    @ValueSource(strings = {"bogus"})
    void postUnknownOrNullActionIsRejected(String action) throws Exception {
        authenticated();
        when(req.getParameter("action")).thenReturn(action);
        servlet.doPost(req, resp);
        verify(session).setAttribute(EconomicServlet.ATTR_FLASH_ERROR, "Azione non valida");
        servlet.doPost(req, resp);
        verifyNoInteractions(control);
    }

    @Test
    void postControlErrorsAreStoredInSession() throws Exception {
        authenticated();
        when(req.getParameter("action")).thenReturn("addExpense");
        when(req.getParameter("amount")).thenReturn("5");
        when(control.recordExpense(USER, 5.0, null)).thenThrow(new ValidationException("msg"));
        servlet.doPost(req, resp);
        verify(session).setAttribute(EconomicServlet.ATTR_FLASH_ERROR, "msg");

        doThrow(new DataAccessException("x")).when(control).recordExpense(USER, 5.0, null);
        servlet.doPost(req, resp);
        verify(session).setAttribute(EconomicServlet.ATTR_FLASH_ERROR, EconomicServlet.DB_ERROR_MESSAGE);
    }

    @Test
    void redirectIoFailureSetsServerError() throws Exception {
        authenticated();
        when(req.getParameter("action")).thenReturn("x");
        doThrow(new IOException("boom")).when(resp).sendRedirect(CTX + "/economic");
        when(resp.isCommitted()).thenReturn(false);
        servlet.doPost(req, resp);
        verify(resp).setStatus(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
    }

    @Test
    void redirectIoFailureWhenCommittedDoesNotChangeStatus() throws Exception {
        authenticated();
        when(req.getParameter("action")).thenReturn("x");
        doThrow(new IOException("boom")).when(resp).sendRedirect(CTX + "/economic");
        when(resp.isCommitted()).thenReturn(true);
        servlet.doPost(req, resp);
        verify(resp, never()).setStatus(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
    }
}
