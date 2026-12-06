package indispensabile.presentation;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import indispensabile.logic.exception.AccountLockedException;
import indispensabile.logic.exception.AuthenticationException;
import indispensabile.logic.exception.DataAccessException;
import indispensabile.logic.exception.ValidationException;
import indispensabile.model.User;
import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.HttpSession;
import java.time.LocalDateTime;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InOrder;

/**
 * Test di {@link LoginServlet}.
 *
 * <p>Category Partition: sessione (assente | autenticata); metodo (GET | POST); esito control (successo |
 * ValidationException | AuthenticationException | AccountLockedException | DataAccessException);
 * vecchia sessione (assente | presente). Vincolo: sessione vecchia invalidata prima della creazione della nuova.
 */
class LoginServletTest extends AuthServletTestBase {

    private LoginServlet servlet() {
        return new LoginServlet(control);
    }

    @Test
    void get_unauthenticated_forwardsToViewAndMovesFlash() throws Exception {
        when(req.getSession(false)).thenReturn(session);
        when(session.getAttribute("success")).thenReturn("ok");
        RequestDispatcher rd = dispatcher(LoginServlet.VIEW);
        servlet().doGet(req, resp);
        verify(req).setAttribute("success", "ok");
        verify(session).removeAttribute("success");
        verify(rd).forward(req, resp);
    }

    @Test
    void get_authenticated_redirectsHome() throws Exception {
        authenticated();
        servlet().doGet(req, resp);
        verify(resp).sendRedirect(CTX + "/home");
    }

    @Test
    void post_success_replacesSession() throws Exception {
        User u = new User();
        u.setId(5);
        u.setUsername("dummyuser");
        params("email", "a@b.it", "password", DUMMY_PWD);
        when(control.login("a@b.it", DUMMY_PWD)).thenReturn(u);
        HttpSession old = mock(HttpSession.class);
        HttpSession fresh = mock(HttpSession.class);
        when(req.getSession(false)).thenReturn(old);
        when(req.getSession(true)).thenReturn(fresh);
        servlet().doPost(req, resp);
        InOrder o = inOrder(old, req);
        o.verify(old).invalidate();
        o.verify(req).getSession(true);
        verify(fresh).setAttribute(AuthFilter.SESSION_USER_ID, 5);
        verify(fresh).setAttribute("username", "dummyuser");
        verify(fresh).setAttribute("onboardingCompleted", false);
        verify(resp).sendRedirect(CTX + "/home");
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void post_success_setsOnboardingCompletedFromUser(boolean completed) throws Exception {
        // Partizioni: User.onboardingCompleted {true, false} -> attributo di sessione Boolean uguale
        User u = new User();
        u.setId(5);
        u.setUsername("dummyuser");
        u.setOnboardingCompleted(completed);
        params("email", "a@b.it", "password", DUMMY_PWD);
        when(control.login("a@b.it", DUMMY_PWD)).thenReturn(u);
        when(req.getSession(false)).thenReturn(null);
        when(req.getSession(true)).thenReturn(session);
        servlet().doPost(req, resp);
        verify(session).setAttribute("onboardingCompleted", completed);
    }

    @Test
    void post_success_withoutOldSession_createsNewOne() throws Exception {
        User u = new User();
        u.setId(5);
        u.setUsername("dummyuser");
        params("email", "a@b.it", "password", DUMMY_PWD);
        when(control.login("a@b.it", DUMMY_PWD)).thenReturn(u);
        when(req.getSession(false)).thenReturn(null);
        when(req.getSession(true)).thenReturn(session);
        servlet().doPost(req, resp);
        verify(session).setAttribute(AuthFilter.SESSION_USER_ID, 5);
        verify(resp).sendRedirect(CTX + "/home");
    }

    static Stream<Arguments> failures() {
        return Stream.of(
                Arguments.of(new ValidationException("email non valida"), "email non valida"),
                Arguments.of(new AuthenticationException("Credenziali errate"), "Credenziali errate"),
                Arguments.of(new DataAccessException("db"), AuthServletBase.DB_ERROR_MESSAGE));
    }

    @ParameterizedTest
    @MethodSource("failures")
    void post_failure_forwardsWithError(RuntimeException ex, String expected) throws Exception {
        params("email", "a@b.it", "password", DUMMY_PWD);
        when(control.login(any(), any())).thenThrow(ex);
        RequestDispatcher rd = dispatcher(LoginServlet.VIEW);
        servlet().doPost(req, resp);
        verify(req).setAttribute("error", expected);
        verify(rd).forward(req, resp);
        verify(req, never()).getSession(true);
    }

    @Test
    void post_accountLocked_forwardsWithLockMessage() throws Exception {
        AccountLockedException ex = new AccountLockedException(LocalDateTime.of(2026, 1, 1, 10, 15));
        params("email", "a@b.it", "password", DUMMY_PWD);
        when(control.login(any(), any())).thenThrow(ex);
        RequestDispatcher rd = dispatcher(LoginServlet.VIEW);
        servlet().doPost(req, resp);
        verify(req).setAttribute("error", ex.getMessage());
        verify(rd).forward(req, resp);
    }

    @Test
    void init_keepsInjectedControl_andPublicCtorBuildsOne() throws Exception {
        LoginServlet s = servlet();
        s.init();
        assertSame(control, s.control);
        LoginServlet prod = new LoginServlet();
        prod.init();
        assertNotNull(prod.control);
    }
}
