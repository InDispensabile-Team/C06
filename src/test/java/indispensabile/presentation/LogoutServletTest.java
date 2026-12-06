package indispensabile.presentation;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.junit.jupiter.api.Test;

/** Test di {@link LogoutServlet}. Category Partition: metodo (GET | POST); sessione (presente | assente). */
class LogoutServletTest {

    private final HttpServletRequest req = mock(HttpServletRequest.class);
    private final HttpServletResponse resp = mock(HttpServletResponse.class);
    private final HttpSession session = mock(HttpSession.class);
    private final LogoutServlet servlet = new LogoutServlet();

    @Test
    void get_doesNotInvalidate_redirectsHome() throws Exception {
        when(req.getContextPath()).thenReturn("/app");
        servlet.doGet(req, resp);
        verify(req, never()).getSession(false);
        verify(session, never()).invalidate();
        verify(resp).sendRedirect("/app/home");
    }

    @Test
    void post_withSession_invalidatesAndRedirectsLogin() throws Exception {
        when(req.getContextPath()).thenReturn("/app");
        when(req.getSession(false)).thenReturn(session);
        servlet.doPost(req, resp);
        verify(session).invalidate();
        verify(resp).sendRedirect("/app/login");
    }

    @Test
    void post_withoutSession_stillRedirectsLogin() throws Exception {
        when(req.getContextPath()).thenReturn("/app");
        when(req.getSession(false)).thenReturn(null);
        servlet.doPost(req, resp);
        verify(session, never()).invalidate();
        verify(resp).sendRedirect("/app/login");
    }
}
