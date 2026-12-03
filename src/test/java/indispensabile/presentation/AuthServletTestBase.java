package indispensabile.presentation;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import indispensabile.logic.AuthProfileControl;
import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.junit.jupiter.api.BeforeEach;

/** Fixture condivisa dai test delle Servlet GPR (evita duplicazione): mock di control, request, response, sessione. */
abstract class AuthServletTestBase {

    static final String CTX = "/app";
    static final int SESSION_USER = 7;
    static final String DUMMY_PWD = "Test-dummy1!";

    AuthProfileControl control;
    HttpServletRequest req;
    HttpServletResponse resp;
    HttpSession session;

    @BeforeEach
    void baseSetUp() {
        control = mock(AuthProfileControl.class);
        req = mock(HttpServletRequest.class);
        resp = mock(HttpServletResponse.class);
        session = mock(HttpSession.class);
        when(req.getContextPath()).thenReturn(CTX);
    }

    /** Sessione autenticata (getSession(false) e getSession(true)). */
    void authenticated() {
        when(req.getSession(false)).thenReturn(session);
        when(req.getSession(true)).thenReturn(session);
        when(session.getAttribute(AuthFilter.SESSION_USER_ID)).thenReturn(SESSION_USER);
    }

    RequestDispatcher dispatcher(String view) {
        RequestDispatcher rd = mock(RequestDispatcher.class);
        when(req.getRequestDispatcher(view)).thenReturn(rd);
        return rd;
    }

    void params(String... kv) {
        for (int i = 0; i < kv.length; i += 2) {
            when(req.getParameter(kv[i])).thenReturn(kv[i + 1]);
        }
    }
}
