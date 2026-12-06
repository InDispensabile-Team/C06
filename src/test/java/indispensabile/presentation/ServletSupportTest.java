package indispensabile.presentation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import indispensabile.logic.exception.ValidationException;
import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.io.IOException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Test di {@link ServletSupport}.
 *
 * <p>Category Partition: sessione (assente | userId assente | tipo errato | Integer valido);
 * I/O (successo | IOException | ServletException) x risposta (committed | non committed);
 * numeri (valido | virgola decimale | spazi | non numerico | null).
 */
class ServletSupportTest {

    private static final String MSG = "msg-test";

    private HttpServletRequest req;
    private HttpServletResponse resp;
    private HttpSession session;

    @BeforeEach
    void setUp() {
        req = mock(HttpServletRequest.class);
        resp = mock(HttpServletResponse.class);
        session = mock(HttpSession.class);
    }

    @Test
    void sessionUserId_noSession_null() {
        when(req.getSession(false)).thenReturn(null);
        assertNull(ServletSupport.sessionUserId(req));
    }

    @Test
    void sessionUserId_missingAttribute_null() {
        when(req.getSession(false)).thenReturn(session);
        assertNull(ServletSupport.sessionUserId(req));
    }

    @Test
    void sessionUserId_wrongType_null() {
        when(req.getSession(false)).thenReturn(session);
        when(session.getAttribute(AuthFilter.SESSION_USER_ID)).thenReturn("7");
        assertNull(ServletSupport.sessionUserId(req));
    }

    @Test
    void sessionUserId_valid() {
        when(req.getSession(false)).thenReturn(session);
        when(session.getAttribute(AuthFilter.SESSION_USER_ID)).thenReturn(7);
        assertEquals(7, ServletSupport.sessionUserId(req));
    }

    @Test
    void safeRedirect_ok() throws IOException {
        ServletSupport.safeRedirect(resp, "/x");
        verify(resp).sendRedirect("/x");
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void safeRedirect_ioException_setsErrorOnlyIfNotCommitted(boolean committed) throws IOException {
        doThrow(new IOException("boom")).when(resp).sendRedirect("/x");
        when(resp.isCommitted()).thenReturn(committed);
        ServletSupport.safeRedirect(resp, "/x");
        if (committed) {
            verify(resp, never()).setStatus(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
        } else {
            verify(resp).setStatus(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
        }
    }

    @Test
    void safeForward_ok() throws Exception {
        RequestDispatcher rd = mock(RequestDispatcher.class);
        when(req.getRequestDispatcher("/v")).thenReturn(rd);
        ServletSupport.safeForward(req, resp, "/v");
        verify(rd).forward(req, resp);
    }

    @Test
    void safeForward_servletException_setsError() throws Exception {
        RequestDispatcher rd = mock(RequestDispatcher.class);
        when(req.getRequestDispatcher("/v")).thenReturn(rd);
        doThrow(new ServletException("boom")).when(rd).forward(req, resp);
        ServletSupport.safeForward(req, resp, "/v");
        verify(resp).setStatus(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
    }

    @Test
    void safeForward_ioException_setsError() throws Exception {
        RequestDispatcher rd = mock(RequestDispatcher.class);
        when(req.getRequestDispatcher("/v")).thenReturn(rd);
        doThrow(new IOException("boom")).when(rd).forward(req, resp);
        ServletSupport.safeForward(req, resp, "/v");
        verify(resp).setStatus(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
    }

    @Test
    void moveFlash_noSession_noop() {
        when(req.getSession(false)).thenReturn(null);
        ServletSupport.moveFlashToRequest(req, "a");
        verify(req, never()).setAttribute("a", "v");
    }

    @Test
    void moveFlash_movesPresentAttributesOnly() {
        when(req.getSession(false)).thenReturn(session);
        when(session.getAttribute("a")).thenReturn("va");
        ServletSupport.moveFlashToRequest(req, "a", "b");
        verify(req).setAttribute("a", "va");
        verify(session).removeAttribute("a");
        verify(req, never()).setAttribute(org.mockito.ArgumentMatchers.eq("b"), org.mockito.ArgumentMatchers.any());
        verify(session, never()).removeAttribute("b");
    }

    @ParameterizedTest
    @CsvSource({"12,12", "' 5 ',5", "0,0", "-3,-3"})
    void parseInt_valid(String in, int expected) {
        assertEquals(expected, ServletSupport.parseInt(in, MSG));
    }

    @ParameterizedTest
    @ValueSource(strings = {"abc", "", "1.5"})
    void parseInt_invalid(String in) {
        ValidationException e = assertThrows(ValidationException.class, () -> ServletSupport.parseInt(in, MSG));
        assertEquals(MSG, e.getMessage());
    }

    @Test
    void parseInt_null_throws() {
        assertThrows(ValidationException.class, () -> ServletSupport.parseInt(null, MSG));
    }

    @ParameterizedTest
    @CsvSource({"'1.5',1.5", "'2,5',2.5", "' 3 ',3.0"})
    void parseDouble_valid(String in, double expected) {
        assertEquals(expected, ServletSupport.parseDouble(in, MSG), 0.0001);
    }

    @ParameterizedTest
    @ValueSource(strings = {"x", ""})
    void parseDouble_invalid(String in) {
        assertThrows(ValidationException.class, () -> ServletSupport.parseDouble(in, MSG));
    }

    @Test
    void parseDouble_null_throws() {
        assertThrows(ValidationException.class, () -> ServletSupport.parseDouble(null, MSG));
    }
}
