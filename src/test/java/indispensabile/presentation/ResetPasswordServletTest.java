package indispensabile.presentation;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import indispensabile.logic.exception.DataAccessException;
import indispensabile.logic.exception.ValidationException;
import jakarta.servlet.RequestDispatcher;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * Test di {@link ResetPasswordServlet}.
 *
 * <p>Category Partition: password/conferma (uguali | diverse | null); esito control (successo |
 * ValidationException | DataAccessException); GET con token (valorizzato | assente).
 */
class ResetPasswordServletTest extends AuthServletTestBase {

    private ResetPasswordServlet servlet() {
        return new ResetPasswordServlet(control);
    }

    @Test
    void get_forwardsToView() throws Exception {
        RequestDispatcher rd = dispatcher(ResetPasswordServlet.VIEW);
        servlet().doGet(req, resp);
        verify(rd).forward(req, resp);
        verify(req).setAttribute("token", "");
    }

    @Test
    void get_withToken_prefillsTokenAttribute() throws Exception {
        params("token", "tok-dummy");
        RequestDispatcher rd = dispatcher(ResetPasswordServlet.VIEW);
        servlet().doGet(req, resp);
        verify(req).setAttribute("token", "tok-dummy");
        verify(rd).forward(req, resp);
    }

    @ParameterizedTest
    @CsvSource(nullValues = "NULL", value = {"Test-dummy1!, Altra-dummy2!", "NULL, Test-dummy1!"})
    void post_mismatch_forwardsWithError(String pwd, String conf) throws Exception {
        params("token", "tok", "password", pwd, "confirmPassword", conf);
        RequestDispatcher rd = dispatcher(ResetPasswordServlet.VIEW);
        servlet().doPost(req, resp);
        verify(req).setAttribute("error", ResetPasswordServlet.MSG_PASSWORD_MISMATCH);
        verify(rd).forward(req, resp);
        verify(control, never()).resetPassword(any(), any());
    }

    @Test
    void post_success_flashAndRedirectLogin() throws Exception {
        params("token", "tok", "password", DUMMY_PWD, "confirmPassword", DUMMY_PWD);
        when(req.getSession(true)).thenReturn(session);
        servlet().doPost(req, resp);
        verify(control).resetPassword("tok", DUMMY_PWD);
        verify(session).setAttribute("success", ResetPasswordServlet.MSG_RESET_DONE);
        verify(resp).sendRedirect(CTX + "/login");
    }

    static Stream<Arguments> failures() {
        return Stream.of(
                Arguments.of(new ValidationException("token scaduto"), "token scaduto"),
                Arguments.of(new DataAccessException("db"), AuthServletBase.DB_ERROR_MESSAGE));
    }

    @ParameterizedTest
    @MethodSource("failures")
    void post_controlFailure_forwardsWithError(RuntimeException ex, String expected) throws Exception {
        params("token", "tok", "password", DUMMY_PWD, "confirmPassword", DUMMY_PWD);
        doThrow(ex).when(control).resetPassword(any(), any());
        RequestDispatcher rd = dispatcher(ResetPasswordServlet.VIEW);
        servlet().doPost(req, resp);
        verify(req).setAttribute("error", expected);
        verify(rd).forward(req, resp);
        verify(resp, never()).sendRedirect(any());
    }
}
